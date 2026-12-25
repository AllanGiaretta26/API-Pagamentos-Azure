package com.pagamentos.api.security;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.junit.jupiter.api.Assertions.*;

class CallbackUrlPolicyTest {

    // Endereços literais: não dependem de DNS
    @Test
    void recusaEnderecosNaoPublicos() throws UnknownHostException {
        for (String ip : new String[]{"0.0.0.0", "127.0.0.1", "10.0.0.1", "172.16.0.1", "192.168.1.1",
                "169.254.169.254", "100.64.0.1", "168.63.129.16", "224.0.0.1", "255.255.255.255",
                "::1", "fe80::1", "fd00::1", "64:ff9b::a00:1", "2002:a00:1::1", "::ffff:10.0.0.1"}) {
            assertFalse(CallbackUrlPolicy.isPublico(InetAddress.getByName(ip)), ip);
        }
    }

    @Test
    void aceitaEnderecosPublicos() throws UnknownHostException {
        for (String ip : new String[]{"8.8.8.8", "93.184.216.34", "2606:4700:4700::1111"}) {
            assertTrue(CallbackUrlPolicy.isPublico(InetAddress.getByName(ip)), ip);
        }
    }
}
