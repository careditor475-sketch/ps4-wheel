cmake_minimum_required(VERSION 3.18)
project(ps4wheel C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_EXTENSIONS ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# ---- OpenSSL (crypto only) ----
if(ANDROID)
	include(${CMAKE_CURRENT_SOURCE_DIR}/OpenSSLExternalProject.cmake)
	set(WHEEL_CRYPTO OpenSSL_Crypto)
else()
	# desktop build, used by tools/host-test.sh
	find_package(OpenSSL REQUIRED)
	set(WHEEL_CRYPTO OpenSSL::Crypto)
endif()

# ---- protobuf messages, generated with nanopb ----
if(WHEEL_PREGENERATED_PROTO)
	set(PROTO_DIR ${WHEEL_PREGENERATED_PROTO})
else()
	find_program(PROTOC protoc REQUIRED)
	find_program(PYTHON3 python3 REQUIRED)
	set(PROTO_DIR ${CMAKE_CURRENT_BINARY_DIR}/proto)
	file(MAKE_DIRECTORY ${PROTO_DIR})
	add_custom_command(
		OUTPUT ${PROTO_DIR}/takion.pb.c ${PROTO_DIR}/takion.pb.h
		COMMAND ${PROTOC} -o${PROTO_DIR}/takion.pb -I${CMAKE_CURRENT_SOURCE_DIR}/chiaki/proto
			${CMAKE_CURRENT_SOURCE_DIR}/chiaki/proto/takion.proto
		COMMAND ${PYTHON3} ${CMAKE_CURRENT_SOURCE_DIR}/third_party/nanopb/generator/nanopb_generator.py takion.pb
		WORKING_DIRECTORY ${PROTO_DIR}
		DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/chiaki/proto/takion.proto
		VERBATIM)
endif()

# ---- error correction used by the stream receiver ----
set(GF ${CMAKE_CURRENT_SOURCE_DIR}/third_party/gf-complete)
set(JE ${CMAKE_CURRENT_SOURCE_DIR}/third_party/jerasure)
add_library(jerasure STATIC
	${GF}/src/gf.c ${GF}/src/gf_wgen.c ${GF}/src/gf_w4.c ${GF}/src/gf_w8.c ${GF}/src/gf_w16.c
	${GF}/src/gf_w32.c ${GF}/src/gf_w64.c ${GF}/src/gf_w128.c ${GF}/src/gf_rand.c
	${GF}/src/gf_general.c ${GF}/src/gf_cpu.c
	${JE}/src/galois.c ${JE}/src/jerasure.c ${JE}/src/reed_sol.c ${JE}/src/cauchy.c ${JE}/src/liberation.c)
target_include_directories(jerasure PUBLIC ${GF}/include ${JE}/include)

# ---- Chiaki protocol core + JNI bridge ----
set(CHIAKI_SOURCES
	common sock session thread base64 http log ctrl rpcrypt takion senkusha streamconnection ecdh
	launchspec random gkcrypt audio audioreceiver audiosender videoreceiver frameprocessor
	packetstats discovery congestioncontrol stoppipe reorderqueue feedback feedbacksender
	controller takionsendbuffer time fec regist orientation bitstream)
list(TRANSFORM CHIAKI_SOURCES PREPEND ${CMAKE_CURRENT_SOURCE_DIR}/chiaki/src/)
list(TRANSFORM CHIAKI_SOURCES APPEND .c)

set(NANOPB ${CMAKE_CURRENT_SOURCE_DIR}/third_party/nanopb)
add_library(ps4wheel SHARED
	wheel_jni.c
	stubs.c
	${CHIAKI_SOURCES}
	${PROTO_DIR}/takion.pb.c
	${NANOPB}/pb_common.c ${NANOPB}/pb_decode.c ${NANOPB}/pb_encode.c)
target_include_directories(ps4wheel PRIVATE
	${CMAKE_CURRENT_SOURCE_DIR}/chiaki/include
	${CMAKE_CURRENT_SOURCE_DIR}/chiaki/src
	${NANOPB}
	${PROTO_DIR})
target_compile_definitions(ps4wheel PRIVATE
	PB_C99_STATIC_ASSERT CHIAKI_VERSION="1.10.1"
	CHIAKI_VERSION_MAJOR=1 CHIAKI_VERSION_MINOR=10 CHIAKI_VERSION_PATCH=1)

find_package(Threads REQUIRED)
target_link_libraries(ps4wheel PRIVATE jerasure ${WHEEL_CRYPTO} Threads::Threads)
if(ANDROID)
	add_dependencies(ps4wheel OpenSSL-ExternalProject)
	target_link_libraries(ps4wheel PRIVATE log)
	target_link_options(ps4wheel PRIVATE -Wl,-z,max-page-size=16384)
else()
	find_package(JNI REQUIRED)
	target_include_directories(ps4wheel PRIVATE ${JNI_INCLUDE_DIRS})
	target_link_libraries(ps4wheel PRIVATE m)
	target_link_options(ps4wheel PRIVATE -Wl,--no-undefined)
endif()
