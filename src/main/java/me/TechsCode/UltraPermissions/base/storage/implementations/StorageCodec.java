package me.TechsCode.UltraPermissions.base.storage.implementations;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import me.TechsCode.UltraPermissions.base.security.SafeJson;
import me.TechsCode.UltraPermissions.dependencies.commons.codec.binary.Base64;
import me.TechsCode.UltraPermissions.dependencies.gson.JsonObject;

/** Shared on-disk and SQL row formats, including old raw JSON and hexadecimal rows. */
final class StorageCodec {
   static final int MAX_BYTES = 4 * 1024 * 1024;

   private StorageCodec() {}

   static String encode(JsonObject state) {
      byte[] bytes = state.toString().getBytes(StandardCharsets.UTF_8);
      if (bytes.length > MAX_BYTES * 3 / 4) throw new IllegalArgumentException("Storage value exceeds limit");
      return Base64.encodeBase64String(bytes);
   }

   static JsonObject decode(byte[] bytes) {
      return decode(utf8(bytes));
   }

   static JsonObject decode(String value) {
      if (value == null || value.length() > MAX_BYTES) throw new IllegalArgumentException("Storage value exceeds limit");
      String text = value.strip();
      // Plain hex is also valid Base64. Decode it first; some historic rows wrap hex in Base64.
      if (!hex(text) && Base64.isBase64(text)) text = utf8(Base64.decodeBase64(text)).strip();
      if (hex(text)) text = utf8(HexFormat.of().parseHex(text));
      return SafeJson.object(text, MAX_BYTES);
   }

   private static boolean hex(String text) {
      if (text.isEmpty() || (text.length() & 1) != 0) return false;
      for (int i = 0; i < text.length(); i++) {
         if (!HexFormat.isHexDigit(text.charAt(i))) return false;
      }
      return true;
   }

   private static String utf8(byte[] bytes) {
      if (bytes == null || bytes.length > MAX_BYTES) throw new IllegalArgumentException("Storage value exceeds limit");
      try {
         return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
      } catch (CharacterCodingException malformed) {
         throw new IllegalArgumentException("Invalid UTF-8 in storage", malformed);
      }
   }
}
