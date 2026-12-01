/**********************************************************************
 *
 * Copyright (c) 2026 Olaf Willuhn
 * All rights reserved.
 *
 * This software is copyrighted work licensed under the terms of the
 * Jameica License.  Please consult the file "LICENSE" for details.
 *
 **********************************************************************/

package de.willuhn.jameica.hbci.io;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import javax.xml.xpath.XPathFactory;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/**
 * Tests fuer die Ermittlung der Skonto-Konditionen.
 */
public class TestXRechnungSkonto
{
  private static final String CII_STRUCTURED =
      "<rsm:CrossIndustryInvoice " +
      "xmlns:rsm=\"urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100\" " +
      "xmlns:udt=\"urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100\" " +
      "xmlns:ram=\"urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100\">" +
      "<rsm:SupplyChainTradeTransaction><ram:ApplicableHeaderTradeSettlement>" +
      "<ram:SpecifiedTradePaymentTerms>" +
      "<ram:Description>Zahlbar innerhalb von 30 Tagen</ram:Description>" +
      "<ram:ApplicableTradePaymentDiscountTerms>" +
      "<ram:BasisPeriodMeasure unitCode=\"DAY\">10</ram:BasisPeriodMeasure>" +
      "<ram:BasisAmount>100.00</ram:BasisAmount>" +
      "<ram:CalculationPercent>3.00</ram:CalculationPercent>" +
      "</ram:ApplicableTradePaymentDiscountTerms>" +
      "</ram:SpecifiedTradePaymentTerms>" +
      "</ram:ApplicableHeaderTradeSettlement></rsm:SupplyChainTradeTransaction>" +
      "</rsm:CrossIndustryInvoice>";

  private static final String CII_TEXT =
      "<rsm:CrossIndustryInvoice " +
      "xmlns:rsm=\"urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100\" " +
      "xmlns:ram=\"urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100\">" +
      "<rsm:SupplyChainTradeTransaction><ram:ApplicableHeaderTradeSettlement>" +
      "<ram:SpecifiedTradePaymentTerms>" +
      "<ram:Description>#SKONTO#TAGE=7#PROZENT=3.00#\n#SKONTO#TAGE=14#PROZENT=2.00#\nZahlbar innerhalb 30 Tagen netto</ram:Description>" +
      "</ram:SpecifiedTradePaymentTerms>" +
      "</ram:ApplicableHeaderTradeSettlement></rsm:SupplyChainTradeTransaction>" +
      "</rsm:CrossIndustryInvoice>";

  private static final String UBL_TEXT =
      "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\" " +
      "xmlns:cac=\"urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2\" " +
      "xmlns:cbc=\"urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2\">" +
      "<cbc:ID>UBL-1</cbc:ID>" +
      "<cac:PaymentTerms><cbc:Note>#SKONTO#TAGE=10#PROZENT=2.50#BASISBETRAG=80.00#\n</cbc:Note></cac:PaymentTerms>" +
      "</Invoice>";

  /**
   * Strukturierte Angabe in CII.
   * @throws Exception
   */
  @Test
  public void testStructured() throws Exception
  {
    final List<XRechnungSkonto.Term> terms = parse(CII_STRUCTURED);
    Assertions.assertEquals(1,terms.size());

    final XRechnungSkonto s = XRechnungSkonto.compute(terms,new BigDecimal("119.00"),date("2026-11-20"),date("2026-11-30"));
    Assertions.assertNotNull(s);
    Assertions.assertEquals(0,new BigDecimal("3").compareTo(s.getPercent()));
    Assertions.assertEquals(new BigDecimal("3.00"),s.getDiscount()); // 3% von Basisbetrag 100
    Assertions.assertEquals(date("2026-11-30"),s.getDeadline());

    // Einen Tag spaeter ist die Frist abgelaufen
    Assertions.assertNull(XRechnungSkonto.compute(terms,new BigDecimal("119.00"),date("2026-11-20"),date("2026-12-01")));
  }

  /**
   * Mehrstufiger Skonto im Freitext (CII).
   * @throws Exception
   */
  @Test
  public void testTextMultipleLevels() throws Exception
  {
    final List<XRechnungSkonto.Term> terms = parse(CII_TEXT);
    Assertions.assertEquals(2,terms.size());

    final BigDecimal amount = new BigDecimal("200.00");
    final Date issued = date("2026-11-01");

    XRechnungSkonto s = XRechnungSkonto.compute(terms,amount,issued,date("2026-11-05"));
    Assertions.assertEquals(new BigDecimal("6.00"),s.getDiscount());

    s = XRechnungSkonto.compute(terms,amount,issued,date("2026-11-10"));
    Assertions.assertEquals(new BigDecimal("4.00"),s.getDiscount());
    Assertions.assertEquals(date("2026-11-15"),s.getDeadline());

    Assertions.assertNull(XRechnungSkonto.compute(terms,amount,issued,date("2026-11-16")));
  }

  /**
   * Freitext mit Basisbetrag (UBL).
   * @throws Exception
   */
  @Test
  public void testTextUblWithBasis() throws Exception
  {
    final List<XRechnungSkonto.Term> terms = parse(UBL_TEXT);
    Assertions.assertEquals(1,terms.size());
    final XRechnungSkonto s = XRechnungSkonto.compute(terms,new BigDecimal("100.00"),date("2026-11-01"),date("2026-11-01"));
    Assertions.assertEquals(new BigDecimal("2.00"),s.getDiscount());
  }

  /**
   * Ohne Rechnungsdatum, bei Gutschriften oder ohne Konditionen kein Skonto.
   * @throws Exception
   */
  @Test
  public void testNoDiscount() throws Exception
  {
    final List<XRechnungSkonto.Term> terms = parse(CII_TEXT);
    Assertions.assertNull(XRechnungSkonto.compute(terms,new BigDecimal("100.00"),null,date("2026-11-01")));
    Assertions.assertNull(XRechnungSkonto.compute(terms,new BigDecimal("-100.00"),date("2026-11-01"),date("2026-11-01")));
    Assertions.assertTrue(XRechnungSkonto.parse("Zahlbar sofort ohne Abzug").isEmpty());
  }

  private static List<XRechnungSkonto.Term> parse(String xml) throws Exception
  {
    final Document doc = XRechnungParser.parse(xml.getBytes(StandardCharsets.UTF_8));
    return XRechnungSkonto.parse(doc,XPathFactory.newInstance().newXPath());
  }

  private static Date date(String s) throws Exception
  {
    return new SimpleDateFormat("yyyy-MM-dd").parse(s);
  }
}
