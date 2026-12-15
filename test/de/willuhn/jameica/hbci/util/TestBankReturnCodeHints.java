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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testet die Klasse "BankReturnCodeHints".
 */
final class TestBankReturnCodeHints
{
  /**
   * Testet die Formate, in denen die Meldungen in der Sammelliste der Synchronisierung stehen.
   */
  @Test
  void testFormats()
  {
    // Format von HBCIRetVal.toString(): "code:text"
    assertEquals("9391",BankReturnCodeHints.find("9391:Unbekannte Kundensystem-ID, bitte neu synchronisieren").getCode());
    // Mit Praefix von HBCI4Java
    assertEquals("9942",BankReturnCodeHints.find("Meldung der Bank: 9942:PIN ungueltig").getCode());
    // Format von AbstractHBCIJob: "code - text"
    assertEquals("9076",BankReturnCodeHints.find("Fehlermeldung der Bank: 9076 - Namensabgleich erforderlich").getCode());
  }

  /**
   * Testet, dass bei mehreren Codes der erste bekannte gewinnt.
   */
  @Test
  void testFirstKnownCodeWins()
  {
    assertEquals("9075",BankReturnCodeHints.find("9800:Dialog abgebrochen, 9075:Starke Kundenauthentifizierung notwendig").getCode());
  }

  /**
   * Testet, dass unbekannte Codes und andere Zahlen keinen Hinweis liefern.
   */
  @Test
  void testNoHint()
  {
    assertNull(BankReturnCodeHints.find(null));
    assertNull(BankReturnCodeHints.find(""));
    assertNull(BankReturnCodeHints.find("9800:Dialog abgebrochen"));
    assertNull(BankReturnCodeHints.find("Datum 2026-12-13, Betrag 9391 EUR"));
    assertNull(BankReturnCodeHints.find("Konto 19391: gesperrt"));
  }

  /**
   * Testet, dass alle Eintraege vollstaendig sind und die Links ins Wiki zeigen.
   */
  @Test
  void testEntries()
  {
    assertFalse(BankReturnCodeHints.getAll().isEmpty());
    for (BankReturnCodeHints.Hint h:BankReturnCodeHints.getAll().values())
    {
      assertTrue(h.getCode().matches("[0-9]{4}"),h.getCode());
      assertNotNull(h.getText());
      assertFalse(h.getText().contains("{"),h.getCode());
      if (h.getUrl() != null)
        assertTrue(h.getUrl().startsWith("https://www.willuhn.de/wiki/doku.php?id="),h.getCode());
    }
  }
}
