package de.willuhn.jameica.hbci.server.hbci;

import java.util.ArrayList;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;

import org.kapott.hbci.GV_Result.GVRTermUebList.Entry;
import org.kapott.hbci.status.HBCIRetVal;
import org.kapott.hbci.status.HBCIStatus;

/**
 * Pruefungen, die vor einem destruktiven Bestandsabgleich erfolgen muessen.
 */
final class SepaTerminListSupport
{
  /**
   * Bereinigt die Auftrags-ID und behandelt den Platzhalter der Bank wie eine fehlende ID.
   * @param id die Auftrags-ID.
   * @return die bereinigte ID oder null.
   */
  static String normalizedID(String id)
  {
    if (id == null || id.trim().isEmpty() || "9999999999".equals(id.trim()))
      return null;
    return id.trim();
  }

  /**
   * Kennzeichnet nur fuer den Listenabgleich Auftraege ohne Bank-ID.
   * Diese Kennung darf nie fuer einen Bankauftrag verwendet werden.
   */
  static String anonymousKey(Entry entry)
  {
    try
    {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      String[] values = {entry.other.name, entry.other.iban, entry.other.bic,
          entry.value.getBigDecimalValue().stripTrailingZeros().toPlainString(),
          new java.sql.Date(entry.date.getTime()).toString(),
          entry.usage.length == 0 ? null : entry.usage[0]};
      for (String value : values)
      {
        String s = value == null ? "" : value.trim();
        digest.update((s.length() + ":" + s).getBytes(StandardCharsets.UTF_8));
      }
      return "data:" + HexFormat.of().formatHex(digest.digest());
    }
    catch (NoSuchAlgorithmException e)
    {
      throw new IllegalStateException("SHA-256 nicht verfuegbar",e);
    }
  }

  /**
   * Ordnet die Rohdaten den Eintraegen zu und prueft, ob die Segmente vollstaendig und eindeutig sind.
   * @param entries die ausgewerteten Eintraege.
   * @param raw die Rohdaten der Antwort.
   * @return die Praefixe in der Reihenfolge der Eintraege.
   */
  static List<String> prefixes(Entry[] entries, Properties raw)
  {
    if (entries == null || raw == null)
      throw new IllegalArgumentException("missing result");
    Set<String> segments = new HashSet<String>();
    for (String key : raw.stringPropertyNames())
    {
      if (key.matches("content(?:_[0-9]+)?\\..+"))
        segments.add(key.substring(0,key.indexOf('.')));
    }
    if (segments.size() != entries.length)
      throw new IllegalArgumentException("incomplete segments");

    Set<String> ids = new HashSet<String>();
    List<String> prefixes = new ArrayList<String>();
    for (int i = 0; i < entries.length; i++)
    {
      String prefix = i == 0 ? "content" : "content_" + (i + 1);
      Entry entry = entries[i];
      if (entry == null || !segments.contains(prefix) || raw.getProperty(prefix + ".sepapain") == null)
        throw new IllegalArgumentException("missing segment");
      String id = normalizedID(entry.orderid);
      if (!Objects.equals(id,normalizedID(raw.getProperty(prefix + ".orderid"))) ||
          (id != null && !ids.add(id)))
        throw new IllegalArgumentException("ambiguous order ID");
      prefixes.add(prefix);
    }
    return prefixes;
  }

  /**
   * Prueft den Status auf Fehler und Hinweise auf einen unvollstaendigen Bestand.
   * @param status der Status der Antwort.
   * @return true, wenn der Status einen vollstaendigen Bestand erlaubt.
   */
  static boolean isCompleteStatus(HBCIStatus status)
  {
    if (status == null || status.hasErrors() || status.hasExceptions())
      return false;
    for (HBCIRetVal v : status.getWarnings())
    {
      if ("3040".equals(v.code) || "3956".equals(v.code))
        return false;
    }
    return true;
  }
}
