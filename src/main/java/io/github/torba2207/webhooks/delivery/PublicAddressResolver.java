package io.github.torba2207.webhooks.delivery;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;

/**
 * Protects from SSRF: refuses hosts that resolve to anything but public addresses. The HTTP client connects
 * to exactly the addresses returned here, so DNS cannot change between the check and the connection.
 */
class PublicAddressResolver implements DnsResolver {

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
        InetAddress[] addresses = SystemDefaultDnsResolver.INSTANCE.resolve(host);
        for (InetAddress address : addresses) {
            if (!isPublic(address)) {
                throw new BlockedAddressException(host);
            }
        }
        return addresses;
    }

    @Override
    public String resolveCanonicalHostname(String host) throws UnknownHostException {
        return SystemDefaultDnsResolver.INSTANCE.resolveCanonicalHostname(host);
    }

    static boolean isPublic(InetAddress address) {
        byte[] bytes = address.getAddress();
        return address instanceof Inet4Address ? isPublicIpv4(bytes) : isPublicIpv6(bytes);
    }

    private static boolean isPublicIpv4(byte[] ip) {
        int a = ip[0] & 0xff;
        int b = ip[1] & 0xff;
        int c = ip[2] & 0xff;
        return !(a == 0 // this network
                || a == 10 // private
                || (a == 100 && b >= 64 && b <= 127) // carrier-grade NAT
                || a == 127 // loopback
                || (a == 169 && b == 254) // link-local, cloud metadata
                || (a == 172 && b >= 16 && b <= 31) // private
                || (a == 192 && b == 0 && (c == 0 || c == 2)) // protocol assignments, documentation
                || (a == 192 && b == 88 && c == 99) // deprecated 6to4 relay
                || (a == 192 && b == 168) // private
                || (a == 198 && (b == 18 || b == 19)) // benchmarking
                || (a == 198 && b == 51 && c == 100) // documentation
                || (a == 203 && b == 0 && c == 113) // documentation
                || a >= 224); // multicast, reserved, broadcast
    }

    /**
     * Only global unicast (2000::/3) is allowed, which excludes loopback, link-local, unique local, multicast and NAT64.
     * Special ranges inside it, including those that embed IPv4 addresses, are excluded separately.
     */
    private static boolean isPublicIpv6(byte[] ip) {
        int first = (ip[0] & 0xff) << 8 | ip[1] & 0xff;
        int second = (ip[2] & 0xff) << 8 | ip[3] & 0xff;
        return (first & 0xe000) == 0x2000
                && !(first == 0x2001 && second < 0x0200) // protocol assignments, Teredo
                && !(first == 0x2001 && second == 0x0db8) // documentation
                && first != 0x2002 // 6to4
                && !(first == 0x3fff && second < 0x1000); // documentation
    }
}
