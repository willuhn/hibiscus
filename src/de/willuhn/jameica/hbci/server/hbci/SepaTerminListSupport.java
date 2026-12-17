package de.willuhn.jameica.hbci.server.hbci;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;

import org.kapott.hbci.GV_Result.GVRTermUebList.Entry;
import org.kapott.hbci.status.HBCIRetVal;
import org.kapott.hbci.status.HBCIStatus;

/** Pruefungen, die vor einem destruktiven Bestandsabgleich erfolgen muessen. */
final class SepaTerminListSupport
{
  static String normalizedID(String id)
  {
    if (id == null || id.trim().isEmpty() || "9999999999".equals(id.trim()))
      return null;
    return id.trim();
  }

  static List<String> prefixes(Entry[] entries, Properties raw)
  {
    if (entries == null || raw == null)
      throw new IllegalArgumentException("missing result");
    Set<String> segments = new HashSet<String>();
    for (String key : raw.stringPropertyNames())
      if (key.matches("content(?:_[0-9]+)?\\..+"))
        segments.add(key.substring(0,key.indexOf('.')));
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

  static boolean isCompleteStatus(HBCIStatus status)
  {
    if (status == null || status.hasErrors() || status.hasExceptions())
      return false;
    for (HBCIRetVal v : status.getWarnings())
      if ("3040".equals(v.code) || "3956".equals(v.code))
        return false;
    return true;
  }
}
