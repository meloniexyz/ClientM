package com.kangetsulyrics.lyrics;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.kangetsulyrics.KangetsuLyrics;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.Map.Entry;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

public final class Http {
   private static SSLSocketFactory sockets;
   private static boolean socketsTried;

   private Http() {
   }

   public static Http.Response request(String var0, String var1, Map<String, String> var2, String var3, int var4) throws IOException {
      return send(var0, var1, var2, var3 == null ? null : var3.getBytes(StandardCharsets.UTF_8), var4);
   }

   public static Http.Response send(String var0, String var1, Map<String, String> var2, byte[] var12, int var4) throws IOException {
      HttpURLConnection var5 = (HttpURLConnection)new URL(var1).openConnection();
      if (var5 instanceof HttpsURLConnection) {
         SSLSocketFactory var6 = sockets();
         if (var6 != null) {
            ((HttpsURLConnection)var5).setSSLSocketFactory(var6);
         }
      }

      var5.setConnectTimeout(6000);
      var5.setReadTimeout(var4);
      var5.setInstanceFollowRedirects(true);
      var5.setRequestMethod(var0);
      var5.setRequestProperty("Accept-Encoding", "identity");
      if (var2 != null) {
         for (Entry var7 : var2.entrySet()) {
            var5.setRequestProperty((String)var7.getKey(), (String)var7.getValue());
         }
      }

      if (var12 != null) {
         var5.setDoOutput(true);
         OutputStream var14 = var5.getOutputStream();

         try {
            var14.write(var12);
         } finally {
            var14.close();
         }
      }

      int var13 = var5.getResponseCode();
      InputStream var15 = var13 >= 400 ? var5.getErrorStream() : var5.getInputStream();
      byte[] var8 = var15 == null ? new byte[0] : readAll(var15);
      var5.disconnect();
      return new Http.Response(var13, var8);
   }

   public static Http.Response get(String var0, Map<String, String> var1, int var2) throws IOException {
      return request("GET", var0, var1, null, var2);
   }

   public static JsonElement json(String var0, Map<String, String> var1) {
      try {
         Http.Response var2 = get(var0, var1, 8000);
         return var2.code != 200 ? null : new JsonParser().parse(var2.text());
      } catch (Exception var3) {
         return null;
      }
   }

   public static byte[] readAll(InputStream var0) throws IOException {
      byte[] var4;
      try {
         ByteArrayOutputStream var1 = new ByteArrayOutputStream();
         byte[] var2 = new byte[8192];

         int var3;
         while ((var3 = var0.read(var2)) > 0) {
            var1.write(var2, 0, var3);
         }

         var4 = var1.toByteArray();
      } finally {
         var0.close();
      }

      return var4;
   }

   public static String enc(String var0) {
      try {
         return URLEncoder.encode(var0, "UTF-8");
      } catch (Exception var2) {
         return var0;
      }
   }

   private static synchronized SSLSocketFactory sockets() {
      if (socketsTried) {
         return sockets;
      } else {
         socketsTried = true;

         try {
            TrustManagerFactory var0 = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            var0.init((KeyStore)null);
            final X509TrustManager var1 = first(var0.getTrustManagers());
            KeyStore var2 = KeyStore.getInstance(KeyStore.getDefaultType());
            var2.load(null, null);
            InputStream var3 = Http.class.getResourceAsStream("/kangetsulyrics/extra-roots.pem");
            if (var3 == null) {
               return null;
            }

            Collection var4;
            try {
               var4 = CertificateFactory.getInstance("X.509").generateCertificates(var3);
            } finally {
               var3.close();
            }

            int var5 = 0;

            for (Certificate var7 : (java.lang.Iterable<Certificate>) var4) {
               var2.setCertificateEntry("kangetsu-" + var5++, var7);
            }

            TrustManagerFactory var14 = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            var14.init(var2);
            final X509TrustManager var15 = first(var14.getTrustManagers());
            X509TrustManager var8 = new X509TrustManager() {
               @Override
               public void checkClientTrusted(X509Certificate[] var1x, String var2x) throws CertificateException {
                  var1.checkClientTrusted(var1x, var2x);
               }

               @Override
               public void checkServerTrusted(X509Certificate[] var1x, String var2x) throws CertificateException {
                  try {
                     var1.checkServerTrusted(var1x, var2x);
                  } catch (CertificateException var4x) {
                     var15.checkServerTrusted(var1x, var2x);
                  }
               }

               @Override
               public X509Certificate[] getAcceptedIssuers() {
                  ArrayList var1x = new ArrayList();

                  for (X509Certificate var5x : var1.getAcceptedIssuers()) {
                     var1x.add(var5x);
                  }

                  for (X509Certificate var9 : var15.getAcceptedIssuers()) {
                     var1x.add(var9);
                  }

                  return (X509Certificate[]) var1x.toArray(new X509Certificate[0]);
               }
            };
            SSLContext var9 = SSLContext.getInstance("TLS");
            var9.init(null, new TrustManager[]{var8}, null);
            sockets = var9.getSocketFactory();
         } catch (Exception var13) {
            KangetsuLyrics.LOG.warn("Couldn't add the extra certificate authorities; using Java's own", var13);
         }

         return sockets;
      }
   }

   private static X509TrustManager first(TrustManager[] var0) {
      for (TrustManager var4 : var0) {
         if (var4 instanceof X509TrustManager) {
            return (X509TrustManager)var4;
         }
      }

      throw new IllegalStateException("no X509TrustManager");
   }

   public static final class Response {
      public final int code;
      public final byte[] body;

      Response(int var1, byte[] var2) {
         this.code = var1;
         this.body = var2;
      }

      public String text() {
         return new String(this.body, StandardCharsets.UTF_8);
      }
   }
}
