package com.ashkan.industrial.webhook;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** SSRF-aware URL validation and cryptographic helpers for outbound integrations. */
public final class WebhookSecurity {
    private WebhookSecurity() {}
    public static String validateUrl(String raw) {
        if(raw==null||raw.isBlank()) throw new IllegalArgumentException("Webhook URL الزامی است");
        try {
            URI uri=URI.create(raw.trim());
            String scheme=uri.getScheme(); String host=uri.getHost();
            if(!("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme))) throw new IllegalArgumentException("Webhook فقط از HTTP/HTTPS پشتیبانی می‌کند");
            if(host==null||host.isBlank()) throw new IllegalArgumentException("Webhook URL معتبر نیست");
            for(InetAddress address:InetAddress.getAllByName(host)) if(isBlocked(address)) throw new IllegalArgumentException("Webhook URL به آدرس خصوصی/Loopback اشاره می‌کند و برای جلوگیری از SSRF مسدود شد");
            return uri.toString();
        } catch(IllegalArgumentException e){throw e;} catch(Exception e){throw new IllegalArgumentException("Webhook URL معتبر نیست",e);}
    }
    private static boolean isBlocked(InetAddress a){return a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress()||a.isMulticastAddress();}
    public static String sha256(String s){try{return hex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    public static String hmac(String secret,String message){try{var mac=javax.crypto.Mac.getInstance("HmacSHA256");mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));return hex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format("%02x",x));return s.toString();}
}
