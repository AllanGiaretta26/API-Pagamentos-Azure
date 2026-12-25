package com.pagamentos.api.security;

import com.pagamentos.api.exception.InvalidCallbackUrlException;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;

// Proteção contra SSRF: o servidor só chama destinos HTTPS com endereço público.
// Também é o DnsResolver do cliente HTTP, então o endereço conferido é o mesmo
// usado na conexão (sem janela para DNS rebinding).
@Component
public class CallbackUrlPolicy implements DnsResolver {

    private final DnsResolver dns;

    @Autowired
    public CallbackUrlPolicy() {
        this(SystemDefaultDnsResolver.INSTANCE);
    }

    public CallbackUrlPolicy(DnsResolver dns) {
        this.dns = dns;
    }

    public URI validar(String url) {
        try {
            URI uri = new URI(url);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getRawUserInfo() != null) {
                throw new InvalidCallbackUrlException();
            }
            resolve(uri.getHost());
            return uri;
        } catch (URISyntaxException | UnknownHostException e) {
            throw new InvalidCallbackUrlException();
        }
    }

    // Se qualquer endereço do host não for público, recusa o host inteiro
    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
        InetAddress[] enderecos = dns.resolve(host);
        for (InetAddress endereco : enderecos) {
            if (!isPublico(endereco)) {
                throw new UnknownHostException("Destino não permitido: " + host);
            }
        }
        return enderecos;
    }

    @Override
    public String resolveCanonicalHostname(String host) throws UnknownHostException {
        return dns.resolveCanonicalHostname(host);
    }

    static boolean isPublico(InetAddress endereco) {
        if (endereco.isAnyLocalAddress() || endereco.isLoopbackAddress()
                || endereco.isLinkLocalAddress() || endereco.isSiteLocalAddress()
                || endereco.isMulticastAddress()) {
            return false;
        }

        byte[] bytes = endereco.getAddress();
        int a = bytes[0] & 0xff;
        int b = bytes[1] & 0xff;
        int c = bytes[2] & 0xff;
        int d = bytes[3] & 0xff;

        if (endereco instanceof Inet4Address) {
            return !(a == 0
                    || (a == 100 && b >= 64 && b <= 127)           // CGNAT
                    || (a == 192 && b == 0 && (c == 0 || c == 2))  // reservado/documentação
                    || (a == 198 && (b == 18 || b == 19))          // benchmark
                    || (a == 198 && b == 51 && c == 100)
                    || (a == 203 && b == 0 && c == 113)
                    || (a == 168 && b == 63 && c == 129 && d == 16) // serviço interno da Azure
                    || a >= 240);                                  // reservado e broadcast
        }

        // IPv6: só unicast global (2000::/3), sem faixas que embutem IPv4
        boolean unicastGlobal = (a & 0xe0) == 0x20;
        boolean sixToFour = a == 0x20 && b == 0x02;
        boolean teredoOuDocumentacao = a == 0x20 && b == 0x01
                && ((c == 0 && d == 0) || (c == 0x0d && d == 0xb8));
        return unicastGlobal && !sixToFour && !teredoOuDocumentacao;
    }
}
