/**********************************************************************
 *
 * Copyright (c) 2026 Olaf Willuhn
 * All rights reserved.
 *
 * This software is copyrighted work licensed under the terms of the
 * Jameica License.  Please consult the file "LICENSE" for details.
 *
 **********************************************************************/

package de.willuhn.jameica.hbci.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liefert zu haeufigen Rueckmeldecodes der Bank einen kurzen Hinweis zur Behebung
 * und optional einen Link auf den passenden Abschnitt im Wiki.
 * Die Texte sind die deutschen Original-Texte und werden erst beim Anzeigen per
 * i18n.tr() uebersetzt. Framework-unabhaengig gehalten (keine Jameica-Laufzeitabhaengigkeit),
 * damit die Zuordnung isoliert unit-testbar bleibt.
 *
 * @since 2.13.0
 */
public class BankReturnCodeHints
{
  private final static String WIKI = "https://www.willuhn.de/wiki/doku.php?id=";

  /**
   * Erkennt einen 4-stelligen Rueckmeldecode, dem ein ":" oder " -" folgt.
   * Beispiele: "9391:Unbekannte Kundensystem-ID", "9942 - PIN ungueltig".
   */
  private final static Pattern CODE = Pattern.compile("(?<![0-9])([0-9]{4})(?=\\s*[:\\-])");

  private final static Map<String,Hint> HINTS;

  static
  {
    Map<String,Hint> m = new LinkedHashMap<String,Hint>();
    add(m,"9391","Die Bank kennt die gespeicherte Kundensystem-ID nicht mehr. Öffnen Sie den Bank-Zugang und klicken Sie auf \"Synchronisieren\".",
        WIKI + "support:faq#bpd_aktualisieren_synchronisieren");
    add(m,"9076","Die Bank verlangt einen Abgleich des Empfängernamens (VoP). Öffnen Sie den Bank-Zugang und klicken Sie einmalig auf \"Synchronisieren\".",
        WIKI + "vop#die_vop-pruefung_funktioniert_auch_in_hibiscus_2120_nicht");
    add(m,"9942","Die Bank hat die Anmeldung abgelehnt. Prüfen Sie PIN und Benutzerkennung. Bei einem neuen Zugang muss die Start-PIN meist zuerst im Online-Banking der Bank geändert werden.",
        null);
    add(m,"9931","Der Zugang oder das Konto ist bei der Bank gesperrt. Die Sperre kann in der Regel nur im Online-Banking oder von der Bank aufgehoben werden.",
        null);
    add(m,"9075","Die Bank verlangt eine starke Kundenauthentifizierung (TAN). Die eigentliche Ursache steht meist in einer Meldung davor. Hilft das nicht, setzen Sie das TAN-Verfahren zurück und synchronisieren Sie den Bank-Zugang.",
        WIKI + "support:list:tan-verfahren#tan-verfahren_wechseln");
    add(m,"3956","Die Freigabe des Auftrages in der App der Bank steht noch aus. Bitte bestätigen Sie den Auftrag in der App.",
        WIKI + "support:list:tan-verfahren#pushtan_20_direktfreigabe");
    add(m,"9078","Die Bank erkennt das Banking-Programm nicht als registriert. Ursache ist meist eine veraltete Version. Aktualisieren Sie Hibiscus und synchronisieren Sie anschließend den Bank-Zugang.",
        WIKI + "support:faq#bpd_aktualisieren_synchronisieren");
    add(m,"9400","Die Bank erlaubt keinen anonymen Dialog. Hibiscus ruft die Bank-Parameter dann mit Anmeldung ab. Die Meldung ist in der Regel harmlos.",
        null);
    add(m,"9010","Häufige Ursachen: Der abgefragte Zeitraum ist für die Bank zu groß, oder (bei Schlüsseldatei) es ist bei der Bank bereits ein Schlüssel hinterlegt.",
        WIKI + "support:faq#schluesseldatei_schluesseleinreichung_wurde_abgelehnt");
    add(m,"9210","Häufige Ursachen: Die PIN wurde nach Fehleingaben gesperrt, oder das Konto ist mit dieser Benutzerkennung nicht abrufbar (z.B. Konto einer anderen Person - dafür ist ein eigener Bank-Zugang nötig).",
        WIKI + "support:list:banken:misc:pintan#postbankpin_tan");
    HINTS = Collections.unmodifiableMap(m);
  }

  private static void add(Map<String,Hint> m, String code, String text, String url)
  {
    m.put(code,new Hint(code,text,url));
  }

  /**
   * Sucht in der Meldung nach einem bekannten Rueckmeldecode.
   * @param message die Meldung, wie sie von der Bank bzw. HBCI4Java kommt.
   * @return der Hinweis zum ersten bekannten Code oder NULL, wenn keiner gefunden wurde.
   */
  public static Hint find(String message)
  {
    if (message == null || message.length() == 0)
      return null;

    Matcher matcher = CODE.matcher(message);
    while (matcher.find())
    {
      Hint h = HINTS.get(matcher.group(1));
      if (h != null)
        return h;
    }
    return null;
  }

  /**
   * Liefert die Liste aller bekannten Hinweise.
   * @return Liste aller bekannten Hinweise, Schluessel ist der Rueckmeldecode.
   */
  public static Map<String,Hint> getAll()
  {
    return HINTS;
  }

  /**
   * Ein Hinweis zu einem Rueckmeldecode.
   */
  public static class Hint
  {
    private final String code;
    private final String text;
    private final String url;

    private Hint(String code, String text, String url)
    {
      this.code = code;
      this.text = text;
      this.url  = url;
    }

    /**
     * @return der Rueckmeldecode.
     */
    public String getCode()
    {
      return this.code;
    }

    /**
     * @return der deutsche Hinweis-Text. Muss beim Anzeigen per i18n.tr() uebersetzt werden.
     */
    public String getText()
    {
      return this.text;
    }

    /**
     * @return optionaler Link auf den passenden Wiki-Abschnitt oder NULL.
     */
    public String getUrl()
    {
      return this.url;
    }
  }
}
