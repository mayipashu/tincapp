/*
 * Tinc Mesh VPN: Android client and user interface
 * Copyright (C) 2017-2026 Euxane P. TRAN-GIRARD
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.pacien.tincapp.config

/**
 * Reader for the single-file profile understood by the mayipashu/tinc fork
 * (`tinc up --config FILE`).
 *
 * The app only needs the handful of values that describe the Android VPN
 * interface: the node address, the routes to install, DNS servers and the MTU.
 * Everything else (peers, discovery sources, shared secret, transport options)
 * is left to the daemon, which materialises the profile itself into tinc.conf
 * and the hosts directory.
 *
 * Sections mirror the fork's parser:
 *
 *   [node]       Name, Address (CIDR), Subnet, MTU
 *   [network]    Mode, Port, Secret, TCPOnly, AdvertiseRoutes, …
 *   [interface]  Route, DNSServer, SearchDomain, MTU   (app-only section)
 *   [peer]       Name, Address, Key, Subnet
 *   [discovery]  URL
 *
 * `[interface]` is not part of the fork's profile; it is read here so that a
 * user who needs a custom route or DNS server can state it in the same file
 * instead of hand-editing network.conf.
 */
data class ProfileConfiguration(
  val nodeName: String,
  val address: CidrAddress?,
  val routes: List<CidrAddress>,
  val dnsServers: List<String>,
  val searchDomains: List<String>,
  val mtu: Int?,
  val mode: String?,
  val hasSecret: Boolean,
  val peerCount: Int,
  val discoveryCount: Int
) {
  /**
   * Translate the profile into the interface settings the VpnService needs.
   *
   * When the profile lists no explicit [interface] Route, the network of the
   * node address is installed so that the rest of the mesh is reachable —
   * e.g. `Address = 10.9.0.3/24` yields the route `10.9.0.0/24`.
   */
  fun toIfaceConfiguration(): VpnInterfaceConfiguration {
    val effectiveRoutes = routes.ifEmpty {
      address?.let { listOfNotNull(it.networkAddress()) } ?: emptyList<CidrAddress>()
    }

    return VpnInterfaceConfiguration(
      addresses = listOfNotNull(address),
      routes = effectiveRoutes,
      dnsServers = dnsServers,
      searchDomains = searchDomains,
      mtu = mtu
    )
  }

  companion object {
    /** Thrown when the pasted profile cannot be used. */
    class InvalidProfileException(message: String) : Exception(message)

    private val SECTION = Regex("^\\[\\s*([A-Za-z0-9_-]+)\\s*]$")
    private val KEY_VALUE = Regex("^([A-Za-z0-9_-]+)\\s*=\\s*(.*)$")

    fun parse(text: String): ProfileConfiguration {
      var nodeName: String? = null
      var address: CidrAddress? = null
      var mtu: Int? = null
      var mode: String? = null
      var hasSecret = false
      var peerCount = 0
      var discoveryCount = 0

      val routes = mutableListOf<CidrAddress>()
      val dnsServers = mutableListOf<String>()
      val searchDomains = mutableListOf<String>()

      var section = ""

      for (rawLine in text.lineSequence()) {
        val line = rawLine.substringBeforeComment().trim()
        if (line.isEmpty()) continue

        val sectionMatch = SECTION.find(line)
        if (sectionMatch != null) {
          section = sectionMatch.groupValues[1].lowercase()
          if (section == "peer") peerCount++
          continue
        }

        val match = KEY_VALUE.find(line) ?: continue
        val key = match.groupValues[1].lowercase()
        val value = match.groupValues[2].unquote().trim()
        if (value.isEmpty()) continue

        when (section) {
          "node" -> when (key) {
            "name" -> nodeName = value
            "address" -> address = parseCidr(value, "node Address")
            "mtu" -> mtu = value.toIntOrNull()
          }
          "network" -> when (key) {
            "mode" -> mode = value
            "secret", "networksecret" -> hasSecret = value.isNotEmpty()
            "mtu" -> if (mtu == null) mtu = value.toIntOrNull()
          }
          "interface" -> when (key) {
            "route", "routes" -> routes += parseCidr(value.substringBefore(' '), "interface Route")
            "dnsserver", "dns" -> dnsServers += value
            "searchdomain", "domain" -> searchDomains += value
            "mtu" -> mtu = value.toIntOrNull()
          }
          "discovery" -> if (key == "url") discoveryCount++
        }
      }

      val resolvedName = nodeName
      if (resolvedName.isNullOrBlank())
        throw InvalidProfileException("missing [node] Name")

      return ProfileConfiguration(
        nodeName = resolvedName,
        address = address,
        routes = routes,
        dnsServers = dnsServers,
        searchDomains = searchDomains,
        mtu = mtu,
        mode = mode,
        hasSecret = hasSecret,
        peerCount = peerCount,
        discoveryCount = discoveryCount
      )
    }

    private fun parseCidr(value: String, what: String): CidrAddress = try {
      CidrAddress.fromSlashSeparated(value)
    } catch (e: Exception) {
      throw InvalidProfileException("invalid $what: $value")
    }

    /** Drop a trailing `#`/`;` comment, but only when preceded by whitespace. */
    private fun String.substringBeforeComment(): String {
      var inQuote = false
      var i = 0
      while (i < length) {
        val c = this[i]
        when {
          c == '"' -> inQuote = !inQuote
          !inQuote && (c == '#' || c == ';') && i > 0 && this[i - 1].isWhitespace() -> return substring(0, i)
        }
        i++
      }
      return this
    }

    private fun String.unquote(): String =
      if (length >= 2 && first() == '"' && last() == '"') substring(1, length - 1) else this
  }
}

/** The network part of this address, e.g. 10.9.0.3/24 → 10.9.0.0/24. */
private fun CidrAddress.networkAddress(): CidrAddress? {
  val hostBits = if (address.contains(':')) 128 - prefix else 32 - prefix
  if (hostBits <= 0) return null

  return try {
    if (address.contains(':')) {
      val masked = java.net.InetAddress.getByName(address)
      val bytes = masked.address
      var remaining = prefix
      for (i in bytes.indices) {
        bytes[i] = when {
          remaining >= 8 -> bytes[i]
          remaining <= 0 -> 0.toByte()
          else -> (bytes[i].toInt() and (0xFF shl (8 - remaining))).toByte()
        }
        remaining -= 8
      }
      CidrAddress(java.net.InetAddress.getByAddress(bytes).hostAddress, prefix)
    } else {
      val value = address.split('.').let { parts ->
        if (parts.size != 4) return null
        parts.fold(0L) { acc, p -> (acc shl 8) or p.toLong() }
      }
      val mask = (0xFFFFFFFFL shl hostBits) and 0xFFFFFFFFL
      val net = value and mask
      CidrAddress(
        listOf(24, 16, 8, 0).joinToString(".") { shift -> ((net shr shift) and 0xFF).toString() },
        prefix
      )
    }
  } catch (e: Exception) {
    null
  }
}
