// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
// JNI bridge between the Kotlin app and the Chiaki protocol library.
// Kotlin never receives callbacks from native threads: registration blocks its caller,
// and session state is stored here and polled.

#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#ifdef __ANDROID__
#include <android/log.h>
#endif

#include <chiaki/common.h>
#include <chiaki/discovery.h>
#include <chiaki/regist.h>
#include <chiaki/session.h>

#define FN(name) Java_com_ps4wheel_app_net_ChiakiNative_##name

// Keep in sync with SessionState in ChiakiNative.kt
enum { STATE_IDLE = 0, STATE_CONNECTING = 1, STATE_CONNECTED = 2, STATE_NEEDS_PIN = 3, STATE_QUIT = 4 };

// ---------------------------------------------------------------- log ring buffer

#define LOG_SIZE 8192
static char log_text[LOG_SIZE];
static size_t log_len;
static pthread_mutex_t log_mutex = PTHREAD_MUTEX_INITIALIZER;
static ChiakiLog wheel_log;

static void log_cb(ChiakiLogLevel level, const char *msg, void *user)
{
	(void)user;
#ifdef __ANDROID__
	__android_log_print(level == CHIAKI_LOG_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO, "ps4wheel", "%s", msg);
#endif
	char line[256];
	int n = snprintf(line, sizeof(line), "%c %.250s", chiaki_log_level_char(level), msg);
	if(n < 0)
		return;
	if((size_t)n > sizeof(line) - 2)
		n = sizeof(line) - 2;
	line[n++] = '\n';
	pthread_mutex_lock(&log_mutex);
	if(log_len + n >= LOG_SIZE)
	{
		size_t drop = LOG_SIZE / 2;
		if(drop > log_len)
			drop = log_len;
		memmove(log_text, log_text + drop, log_len - drop);
		log_len -= drop;
	}
	memcpy(log_text + log_len, line, n);
	log_len += n;
	pthread_mutex_unlock(&log_mutex);
}

// NewStringUTF aborts on invalid modified UTF-8, so only pass ASCII through.
static jstring ascii_string(JNIEnv *env, const char *str)
{
	char *copy = strdup(str ? str : "");
	if(!copy)
		return NULL;
	for(char *c = copy; *c; c++)
		if((unsigned char)*c >= 0x80)
			*c = '?';
	jstring r = (*env)->NewStringUTF(env, copy);
	free(copy);
	return r;
}

static bool read_bytes(JNIEnv *env, jbyteArray array, void *out, size_t size)
{
	if(!array || (size_t)(*env)->GetArrayLength(env, array) != size)
		return false;
	(*env)->GetByteArrayRegion(env, array, 0, (jsize)size, (jbyte *)out);
	return true;
}

JNIEXPORT jint JNICALL FN(nativeInit)(JNIEnv *env, jobject obj)
{
	(void)env; (void)obj;
	chiaki_log_init(&wheel_log, CHIAKI_LOG_INFO | CHIAKI_LOG_WARNING | CHIAKI_LOG_ERROR, log_cb, NULL);
	return (jint)chiaki_lib_init();
}

JNIEXPORT jstring JNICALL FN(nativeLog)(JNIEnv *env, jobject obj)
{
	(void)obj;
	char copy[LOG_SIZE + 1];
	pthread_mutex_lock(&log_mutex);
	memcpy(copy, log_text, log_len);
	copy[log_len] = '\0';
	pthread_mutex_unlock(&log_mutex);
	return ascii_string(env, copy);
}

// ---------------------------------------------------------------- registration

// Result layout: regist_key[16] | rp_key[16] | mac[6] | nickname[32]
#define REGIST_RESULT_SIZE 70

typedef struct
{
	bool success;
	uint8_t data[REGIST_RESULT_SIZE];
} RegistResult;

static void regist_cb(ChiakiRegistEvent *event, void *user)
{
	RegistResult *result = user;
	if(event->type != CHIAKI_REGIST_EVENT_TYPE_FINISHED_SUCCESS || !event->registered_host)
		return;
	ChiakiRegisteredHost *host = event->registered_host;
	memcpy(result->data, host->rp_regist_key, 16);
	memcpy(result->data + 16, host->rp_key, 16);
	memcpy(result->data + 32, host->server_mac, 6);
	memcpy(result->data + 38, host->server_nickname, 32);
	result->success = true;
}

// Blocks until the console answers or Chiaki times out. Call from a background thread.
JNIEXPORT jbyteArray JNICALL FN(nativeRegister)(JNIEnv *env, jobject obj, jstring host_j, jbyteArray account_id, jint pin)
{
	(void)obj;
	ChiakiRegistInfo info;
	memset(&info, 0, sizeof(info));
	info.target = CHIAKI_TARGET_PS4_10; // PS4 system software 8.0 and newer
	info.pin = (uint32_t)pin;
	if(!read_bytes(env, account_id, info.psn_account_id, sizeof(info.psn_account_id)))
		return NULL;

	const char *host = (*env)->GetStringUTFChars(env, host_j, NULL);
	if(!host)
		return NULL;
	info.host = host;

	RegistResult result;
	memset(&result, 0, sizeof(result));
	ChiakiRegist regist;
	memset(&regist, 0, sizeof(regist));
	ChiakiErrorCode err = chiaki_regist_start(&regist, &wheel_log, &info, regist_cb, &result);
	(*env)->ReleaseStringUTFChars(env, host_j, host);
	if(err != CHIAKI_ERR_SUCCESS)
		return NULL;
	chiaki_regist_fini(&regist); // joins the registration thread

	if(!result.success)
		return NULL;
	jbyteArray r = (*env)->NewByteArray(env, REGIST_RESULT_SIZE);
	if(r)
		(*env)->SetByteArrayRegion(env, r, 0, REGIST_RESULT_SIZE, (const jbyte *)result.data);
	return r;
}

// ---------------------------------------------------------------- wake from rest mode

JNIEXPORT jint JNICALL FN(nativeWakeup)(JNIEnv *env, jobject obj, jstring host_j, jbyteArray regist_key)
{
	(void)obj;
	char key[CHIAKI_SESSION_AUTH_SIZE + 1] = { 0 };
	if(!read_bytes(env, regist_key, key, CHIAKI_SESSION_AUTH_SIZE))
		return CHIAKI_ERR_INVALID_DATA;
	// the wakeup credential is the regist key (ASCII hex) read as a number
	uint64_t credential = (uint64_t)strtoull(key, NULL, 16);
	const char *host = (*env)->GetStringUTFChars(env, host_j, NULL);
	if(!host)
		return CHIAKI_ERR_MEMORY;
	ChiakiErrorCode err = chiaki_discovery_wakeup(&wheel_log, NULL, host, credential, false);
	(*env)->ReleaseStringUTFChars(env, host_j, host);
	return (jint)err;
}

// ---------------------------------------------------------------- session

typedef struct
{
	ChiakiSession session;
	pthread_mutex_t mutex;
	int state;
	bool started;
	char message[256];
} WheelSession;

static void set_state(WheelSession *s, int state, const char *message)
{
	pthread_mutex_lock(&s->mutex);
	s->state = state;
	snprintf(s->message, sizeof(s->message), "%s", message);
	pthread_mutex_unlock(&s->mutex);
}

static void event_cb(ChiakiEvent *event, void *user)
{
	WheelSession *s = user;
	switch(event->type)
	{
		case CHIAKI_EVENT_CONNECTED:
			set_state(s, STATE_CONNECTED, "Connected");
			break;
		case CHIAKI_EVENT_LOGIN_PIN_REQUEST:
			set_state(s, STATE_NEEDS_PIN, event->login_pin_request.pin_incorrect
					? "Wrong passcode, try again" : "Enter your PS4 login passcode");
			break;
		case CHIAKI_EVENT_QUIT:
		{
			char message[256];
			snprintf(message, sizeof(message), "%s%s%s", chiaki_quit_reason_string(event->quit.reason),
					event->quit.reason_str ? ": " : "", event->quit.reason_str ? event->quit.reason_str : "");
			set_state(s, STATE_QUIT, message);
			break;
		}
		default:
			break;
	}
}

JNIEXPORT jlong JNICALL FN(nativeCreateSession)(JNIEnv *env, jobject obj, jstring host_j,
		jbyteArray regist_key, jbyteArray rp_key, jbyteArray account_id)
{
	(void)obj;
	ChiakiConnectInfo info;
	memset(&info, 0, sizeof(info));
	if(!read_bytes(env, regist_key, info.regist_key, sizeof(info.regist_key))
			|| !read_bytes(env, rp_key, info.morning, sizeof(info.morning))
			|| !read_bytes(env, account_id, info.psn_account_id, sizeof(info.psn_account_id)))
		return 0;

	WheelSession *s = calloc(1, sizeof(WheelSession));
	if(!s)
		return 0;
	pthread_mutex_init(&s->mutex, NULL);

	const char *host = (*env)->GetStringUTFChars(env, host_j, NULL);
	if(!host)
		goto error;
	info.host = host;
	info.ps5 = false;
	// Input only: Chiaki asks for the smallest stream and drops audio and video packets undecoded.
	info.audio_video_disabled = CHIAKI_AUDIO_VIDEO_DISABLED;
	info.video_profile_auto_downgrade = true;

	ChiakiErrorCode err = chiaki_session_init(&s->session, &info, &wheel_log);
	(*env)->ReleaseStringUTFChars(env, host_j, host);
	if(err != CHIAKI_ERR_SUCCESS)
	{
		CHIAKI_LOGE(&wheel_log, "Session init failed: %s", chiaki_error_string(err));
		goto error;
	}
	chiaki_session_set_event_cb(&s->session, event_cb, s);
	return (jlong)(intptr_t)s;

error:
	pthread_mutex_destroy(&s->mutex);
	free(s);
	return 0;
}

#define SESSION(handle) ((WheelSession *)(intptr_t)(handle))

JNIEXPORT jint JNICALL FN(nativeStart)(JNIEnv *env, jobject obj, jlong handle)
{
	(void)env; (void)obj;
	WheelSession *s = SESSION(handle);
	set_state(s, STATE_CONNECTING, "Connecting");
	ChiakiErrorCode err = chiaki_session_start(&s->session);
	if(err == CHIAKI_ERR_SUCCESS)
		s->started = true;
	else
		set_state(s, STATE_QUIT, chiaki_error_string(err));
	return (jint)err;
}

JNIEXPORT jint JNICALL FN(nativeState)(JNIEnv *env, jobject obj, jlong handle)
{
	(void)env; (void)obj;
	WheelSession *s = SESSION(handle);
	pthread_mutex_lock(&s->mutex);
	int state = s->state;
	pthread_mutex_unlock(&s->mutex);
	return state;
}

JNIEXPORT jstring JNICALL FN(nativeMessage)(JNIEnv *env, jobject obj, jlong handle)
{
	(void)obj;
	WheelSession *s = SESSION(handle);
	char message[256];
	pthread_mutex_lock(&s->mutex);
	memcpy(message, s->message, sizeof(message));
	pthread_mutex_unlock(&s->mutex);
	return ascii_string(env, message);
}

static int16_t clamp_axis(jint v)
{
	return (int16_t)(v < -32768 ? -32768 : v > 32767 ? 32767 : v);
}

static uint8_t clamp_trigger(jint v)
{
	return (uint8_t)(v < 0 ? 0 : v > 255 ? 255 : v);
}

JNIEXPORT void JNICALL FN(nativeSetController)(JNIEnv *env, jobject obj, jlong handle,
		jint buttons, jint l2, jint r2, jint left_x, jint left_y)
{
	(void)env; (void)obj;
	ChiakiControllerState state;
	chiaki_controller_state_set_idle(&state);
	state.buttons = (uint32_t)buttons;
	state.l2_state = clamp_trigger(l2);
	state.r2_state = clamp_trigger(r2);
	state.left_x = clamp_axis(left_x);
	state.left_y = clamp_axis(left_y);
	chiaki_session_set_controller_state(&SESSION(handle)->session, &state);
}

JNIEXPORT void JNICALL FN(nativeSetLoginPin)(JNIEnv *env, jobject obj, jlong handle, jstring pin_j)
{
	(void)obj;
	WheelSession *s = SESSION(handle);
	const char *pin = (*env)->GetStringUTFChars(env, pin_j, NULL);
	if(!pin)
		return;
	set_state(s, STATE_CONNECTING, "Checking passcode");
	chiaki_session_set_login_pin(&s->session, (const uint8_t *)pin, strlen(pin));
	(*env)->ReleaseStringUTFChars(env, pin_j, pin);
}

// Blocks while the session thread shuts down. Call from a background thread, exactly once.
JNIEXPORT void JNICALL FN(nativeStopAndFree)(JNIEnv *env, jobject obj, jlong handle)
{
	(void)env; (void)obj;
	WheelSession *s = SESSION(handle);
	if(s->started)
	{
		chiaki_session_stop(&s->session);
		chiaki_session_join(&s->session);
	}
	chiaki_session_fini(&s->session);
	pthread_mutex_destroy(&s->mutex);
	free(s);
}
