package com.voidcode.picjava.util;

import java.net.InetAddress;
import java.net.UnknownHostException;

/** A parsed CIDR block, e.g. "10.0.0.0/8" or "fd00::/8". */
public final class Cidr {

    private final byte[] network;
    private final int prefixBits;

    private Cidr(byte[] network, int prefixBits) {
        this.network = network;
        this.prefixBits = prefixBits;
    }

    /** Parses a CIDR string, or throws IllegalArgumentException. */
    public static Cidr parse(String s) {
        int slash = s.indexOf('/');
        if (slash < 0) {
            throw new IllegalArgumentException("missing prefix length: " + s);
        }
        try {
            byte[] addr = InetAddress.getByName(s.substring(0, slash)).getAddress();
            int prefix = Integer.parseInt(s.substring(slash + 1));
            if (prefix < 0 || prefix > addr.length * 8) {
                throw new IllegalArgumentException("invalid prefix length: " + s);
            }
            return new Cidr(addr, prefix);
        } catch (UnknownHostException | NumberFormatException e) {
            throw new IllegalArgumentException("invalid CIDR: " + s, e);
        }
    }

    public boolean contains(String ip) {
        byte[] addr;
        try {
            addr = InetAddress.getByName(ip).getAddress();
        } catch (UnknownHostException e) {
            return false;
        }
        if (addr.length != network.length) {
            return false;
        }
        int fullBytes = prefixBits / 8;
        for (int i = 0; i < fullBytes; i++) {
            if (addr[i] != network[i]) {
                return false;
            }
        }
        int remainder = prefixBits % 8;
        if (remainder == 0) {
            return true;
        }
        int mask = 0xFF << (8 - remainder);
        return (addr[fullBytes] & mask) == (network[fullBytes] & mask);
    }
}
