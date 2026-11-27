package dataease.login.sso.util;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

public class RsdUtil {
    private static final int MAX_ENCRYPT_BLOCK = 117;


    private static final String IV_KEY = "0000000000000000";

    public static PublicKey getPublicKey(String publicKey) {
        KeyFactory keyFactory = null;
        try {
            keyFactory = KeyFactory.getInstance("RSA");
            byte[] decodedKey = Base64.getDecoder().decode(publicKey.getBytes());
            X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decodedKey);
            return keyFactory.generatePublic(keySpec);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * AES 解密 dekey 数据，自动兼容 DataEase 2.x 全版本：
     * 1. ≥ 2.10.26：IV = SHA-256(aesKey) 前 16 字节（后端 RsaUtils.deriveIv）
     * 2. ≤ 2.10.25：固定零 IV（IV_KEY）
     * 解密结果必须是合法 Base64（明文为 RSA 公钥串），以此校验方案是否正确
     */
    public static String aesDecrypt(String word, String keyStr) {
        byte[] encrypted = Base64.getDecoder().decode(word);
        SecretKeySpec keySpec = new SecretKeySpec(keyStr.getBytes(java.nio.charset.StandardCharsets.UTF_8), "AES");

        // 方案一：≥ 2.10.26 的派生 IV
        String result = tryAesCbcDecrypt(encrypted, keySpec, deriveIv(keyStr));
        if (isValidBase64(result)) {
            return result;
        }

        // 方案二：≤ 2.10.25 的固定零 IV
        result = tryAesCbcDecrypt(encrypted, keySpec, IV_KEY.getBytes());
        if (isValidBase64(result)) {
            return result;
        }

        throw new RuntimeException(
                "aesDecrypt failed: 无法用任何已知 IV 方案（deriveIv / 固定零 IV）解密 dekey 数据，请确认 DataEase 版本与接口返回格式");
    }

    private static byte[] deriveIv(String key) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] iv = new byte[16];
            System.arraycopy(digest.digest(key.getBytes("UTF-8")), 0, iv, 0, 16);
            return iv;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String tryAesCbcDecrypt(byte[] encrypted, SecretKeySpec keySpec, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5PADDING");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new IvParameterSpec(iv));
            return new String(cipher.doFinal(encrypted), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isValidBase64(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        try {
            Base64.getDecoder().decode(s);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static String encrypt(String data, PublicKey publicKey) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        int inputLen = data.getBytes().length;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int offset = 0;
        byte[] cache;
        int i = 0;
        while (inputLen - offset > 0) {
            if (inputLen - offset > MAX_ENCRYPT_BLOCK) {
                cache = cipher.doFinal(data.getBytes(), offset, MAX_ENCRYPT_BLOCK);
            } else {
                cache = cipher.doFinal(data.getBytes(), offset, inputLen - offset);
            }
            out.write(cache, 0, cache.length);
            i++;
            offset = i * MAX_ENCRYPT_BLOCK;
        }
        byte[] encryptedData = out.toByteArray();
        out.close();
        return Base64.getEncoder().encodeToString(encryptedData);
    }

    public static String aesEncrypt(String src, String secretKey, String iv) throws Exception {
        byte[] raw = secretKey.getBytes("UTF-8");
        SecretKeySpec secretKeySpec = new SecretKeySpec(raw, "AES");
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        IvParameterSpec iv1 = new IvParameterSpec(iv.getBytes());
        cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, iv1);
        byte[] encrypted = cipher.doFinal(src.getBytes("UTF-8"));
        return org.apache.commons.codec.binary.Base64.encodeBase64String(encrypted);
    }



}
