// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
// PS4 Wheel: replaced upstream header. Certificate fetching is only used for
// internet Remote Play and needs libcurl, which this LAN-only build leaves out.
#ifndef CHIAKI_AIA_H
#define CHIAKI_AIA_H

#include <chiaki/common.h>

ChiakiErrorCode chiaki_aia_init(void);

#endif
