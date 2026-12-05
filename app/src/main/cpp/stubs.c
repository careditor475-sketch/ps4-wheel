// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
// Internet Remote Play (PSN hole punching, RUDP) and certificate fetching are not built.
// A LAN session never creates a holepunch session or RUDP handle, so nothing below runs
// except chiaki_aia_init() and chiaki_rudp_message_pointers_free() on an empty message.

#include <string.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <chiaki/remote/holepunch.h>
#include <chiaki/remote/rudp.h>
#include "aia.h"

ChiakiErrorCode chiaki_aia_init(void) { return CHIAKI_ERR_SUCCESS; }

chiaki_socket_t *chiaki_get_holepunch_sock(ChiakiHolepunchSession session, ChiakiHolepunchPortType type)
{
	(void)session;
	(void)type;
	return NULL;
}

uint16_t chiaki_get_ps_ctrl_port(ChiakiHolepunchSession session)
{
	(void)session;
	return 0;
}

void chiaki_get_ps_selected_addr(ChiakiHolepunchSession session, char *ps_ip)
{
	(void)session;
	ps_ip[0] = 0;
}

ChiakiHolepunchRegistInfo chiaki_get_regist_info(ChiakiHolepunchSession session)
{
	(void)session;
	ChiakiHolepunchRegistInfo info;
	memset(&info, 0, sizeof(info));
	return info;
}

void chiaki_holepunch_session_fini(ChiakiHolepunchSession session)
{
	(void)session;
}

ChiakiErrorCode chiaki_holepunch_session_punch_hole(ChiakiHolepunchSession session, ChiakiHolepunchPortType port_type)
{
	(void)session;
	(void)port_type;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode holepunch_session_create_offer(ChiakiHolepunchSession session)
{
	(void)session;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode chiaki_rudp_ack_packet(ChiakiRudp rudp, uint16_t counter_to_ack)
{
	(void)rudp;
	(void)counter_to_ack;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode chiaki_rudp_fini(ChiakiRudp rudp)
{
	(void)rudp;
	return CHIAKI_ERR_SUCCESS;
}

ChiakiRudp chiaki_rudp_init(chiaki_socket_t *sock, ChiakiLog *log)
{
	(void)sock;
	(void)log;
	return NULL;
}

void chiaki_rudp_message_pointers_free(RudpMessage *message)
{
	(void)message;
}

void chiaki_rudp_print_message(ChiakiRudp rudp, RudpMessage *message)
{
	(void)rudp;
	(void)message;
}

ChiakiErrorCode chiaki_rudp_recv_only(ChiakiRudp rudp, size_t buf_size, RudpMessage *message)
{
	(void)rudp;
	(void)buf_size;
	(void)message;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode chiaki_rudp_send_ack_message(ChiakiRudp rudp, uint16_t remote_counter)
{
	(void)rudp;
	(void)remote_counter;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode chiaki_rudp_send_ctrl_message(ChiakiRudp rudp, uint8_t *ctrl_message, size_t ctrl_message_size)
{
	(void)rudp;
	(void)ctrl_message;
	(void)ctrl_message_size;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode chiaki_rudp_send_recv(ChiakiRudp rudp, RudpMessage *message, uint8_t *buf, size_t buf_size, uint16_t remote_counter, RudpPacketType send_type, RudpPacketType recv_type, size_t min_data_size, size_t tries)
{
	(void)rudp;
	(void)message;
	(void)buf;
	(void)buf_size;
	(void)remote_counter;
	(void)send_type;
	(void)recv_type;
	(void)min_data_size;
	(void)tries;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode chiaki_rudp_send_switch_to_stream_connection_message(ChiakiRudp rudp)
{
	(void)rudp;
	return CHIAKI_ERR_UNKNOWN;
}

ChiakiErrorCode chiaki_rudp_stop_pipe_select_single(ChiakiRudp rudp, ChiakiStopPipe *stop_pipe, uint64_t timeout)
{
	(void)rudp;
	(void)stop_pipe;
	(void)timeout;
	return CHIAKI_ERR_UNKNOWN;
}
