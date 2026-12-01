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
import java.math.RoundingMode;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import de.willuhn.logging.Logger;

/**
 * Ermittelt Skonto-Konditionen aus einer XRechnung bzw. ZUGFeRD-/Factur-X-Rechnung.
 * Unterstuetzt werden:
 * <ul>
 *   <li>Die strukturierte Angabe per {@code ram:ApplicableTradePaymentDiscountTerms}
 *       (CII, ZUGFeRD 1.0 sowie ZUGFeRD 2.x/Factur-X Profil EXTENDED)</li>
 *   <li>Die XRechnung-Konvention im Freitext der Zahlungsbedingungen (BT-20)
 *       in der Form {@code #SKONTO#TAGE=14#PROZENT=2.00#BASISBETRAG=100.00#}
 *       (CII: {@code ram:SpecifiedTradePaymentTerms/ram:Description}, UBL: {@code cac:PaymentTerms/cbc:Note})</li>
 * </ul>
 */
final class XRechnungSkonto
{
  private final static Pattern PATTERN_TEXT = Pattern.compile("#\\s*SKONTO\\s*#\\s*TAGE\\s*=\\s*(\\d+)\\s*#\\s*PROZENT\\s*=\\s*(\\d+(?:[.,]\\d+)?)\\s*#(?:\\s*BASISBETRAG\\s*=\\s*(-?\\d+(?:[.,]\\d+)?)\\s*#)?",Pattern.CASE_INSENSITIVE);

  /**
   * Eine einzelne Skonto-Kondition.
   */
  static final class Term
  {
    long period             = 0;
    ChronoUnit unit         = ChronoUnit.DAYS;
    BigDecimal percent      = null;
    BigDecimal basisAmount  = null;
    BigDecimal actualAmount = null;
    Date basisDate          = null;
  }

  private final BigDecimal percent;
  private final BigDecimal discount;
  private final Date deadline;

  /**
   * ct.
   * @param percent der Prozentsatz. Kann NULL sein, wenn nur ein absoluter Betrag angegeben war.
   * @param discount der abzuziehende Betrag.
   * @param deadline Datum, bis zu dem der Skonto in Anspruch genommen werden kann.
   */
  private XRechnungSkonto(BigDecimal percent, BigDecimal discount, Date deadline)
  {
    this.percent  = percent;
    this.discount = discount;
    this.deadline = deadline;
  }

  /**
   * Liefert den Skonto-Prozentsatz.
   * @return der Prozentsatz oder NULL, wenn nur ein absoluter Skonto-Betrag bekannt ist.
   */
  BigDecimal getPercent()
  {
    return this.percent;
  }

  /**
   * Liefert den abzuziehenden Skonto-Betrag.
   * @return der abzuziehende Skonto-Betrag.
   */
  BigDecimal getDiscount()
  {
    return this.discount;
  }

  /**
   * Liefert das Datum, bis zu dem der Skonto in Anspruch genommen werden kann.
   * @return das Datum, bis zu dem der Skonto in Anspruch genommen werden kann.
   */
  Date getDeadline()
  {
    return this.deadline;
  }

  /**
   * Liest alle Skonto-Konditionen aus dem Dokument.
   * @param doc das Dokument.
   * @param xpath XPath-Instanz.
   * @return Liste der gefundenen Konditionen. Nie NULL.
   */
  static List<Term> parse(Document doc, XPath xpath)
  {
    final List<Term> result = new ArrayList<>();
    if (doc == null)
      return result;

    ////////////////////////////////////////////////////////////
    // 1. Strukturierte Angabe (CII)
    try
    {
      final NodeList list = (NodeList) xpath.evaluate("//*[local-name() = 'ApplicableTradePaymentDiscountTerms']",doc,XPathConstants.NODESET);
      for (int i=0;i<list.getLength();++i)
      {
        final Node n = list.item(i);
        try
        {
          final Term t = new Term();
          final String period = xpath.evaluate("*[local-name() = 'BasisPeriodMeasure']",n);
          final String unit   = xpath.evaluate("*[local-name() = 'BasisPeriodMeasure']/@unitCode",n);
          t.percent      = decimal(xpath.evaluate("*[local-name() = 'CalculationPercent']",n));
          t.basisAmount  = decimal(xpath.evaluate("*[local-name() = 'BasisAmount']",n));
          t.actualAmount = decimal(xpath.evaluate("*[local-name() = 'ActualDiscountAmount']",n));
          t.basisDate    = date(xpath.evaluate("*[local-name() = 'BasisDateTime']/*[local-name() = 'DateTimeString']",n));

          final BigDecimal p = decimal(period);
          if (p == null)
          {
            Logger.info("discount terms without period - will be ignored");
            continue;
          }
          t.period = p.longValue();

          if ("WEE".equalsIgnoreCase(unit))
            t.unit = ChronoUnit.WEEKS;
          else if ("MON".equalsIgnoreCase(unit))
            t.unit = ChronoUnit.MONTHS;
          else if (unit != null && !unit.isBlank() && !"DAY".equalsIgnoreCase(unit))
          {
            Logger.info("unsupported unit of discount period: " + unit + " - will be ignored");
            continue;
          }
          result.add(t);
        }
        catch (Exception e)
        {
          Logger.error("unable to read discount terms - will be ignored",e);
        }
      }
    }
    catch (Exception e)
    {
      Logger.error("unable to read discount terms",e);
    }
    //
    ////////////////////////////////////////////////////////////

    ////////////////////////////////////////////////////////////
    // 2. XRechnung-Konvention im Freitext
    try
    {
      final NodeList list = (NodeList) xpath.evaluate("//*[local-name() = 'SpecifiedTradePaymentTerms']/*[local-name() = 'Description'] | //*[local-name() = 'PaymentTerms']/*[local-name() = 'Note']",doc,XPathConstants.NODESET);
      for (int i=0;i<list.getLength();++i)
      {
        result.addAll(parse(list.item(i).getTextContent()));
      }
    }
    catch (Exception e)
    {
      Logger.error("unable to read payment terms",e);
    }
    //
    ////////////////////////////////////////////////////////////

    return result;
  }

  /**
   * Liest die Skonto-Konditionen aus dem Freitext der Zahlungsbedingungen.
   * @param text der Text.
   * @return Liste der Konditionen. Nie NULL.
   */
  static List<Term> parse(String text)
  {
    final List<Term> result = new ArrayList<>();
    if (text == null || text.isBlank())
      return result;

    final Matcher m = PATTERN_TEXT.matcher(text);
    while (m.find())
    {
      final Term t = new Term();
      t.period      = Long.parseLong(m.group(1));
      t.percent     = decimal(m.group(2));
      t.basisAmount = decimal(m.group(3));
      result.add(t);
    }
    return result;
  }

  /**
   * Ermittelt den hoechsten zum angegebenen Datum noch zulaessigen Skonto.
   * @param terms die Skonto-Konditionen.
   * @param amount der Rechnungsbetrag.
   * @param issued das Rechnungsdatum.
   * @param today das aktuelle Datum.
   * @return der Skonto oder NULL, wenn keiner (mehr) zulaessig ist.
   */
  static XRechnungSkonto compute(List<Term> terms, BigDecimal amount, Date issued, Date today)
  {
    if (terms == null || terms.isEmpty())
      return null;

    if (amount == null || amount.signum() <= 0)
    {
      Logger.info("invoice amount not positive - discount will be ignored");
      return null;
    }

    final LocalDate now = local(today != null ? today : new Date());
    XRechnungSkonto best = null;

    for (Term t:terms)
    {
      final Date ref = t.basisDate != null ? t.basisDate : issued;
      if (ref == null)
      {
        Logger.info("no invoice date given, unable to check discount period");
        continue;
      }

      final LocalDate deadline = local(ref).plus(t.period,t.unit);
      if (now.isAfter(deadline))
      {
        Logger.info("discount period expired at " + deadline);
        continue;
      }

      BigDecimal discount = null;
      if (t.actualAmount != null && t.actualAmount.signum() > 0)
      {
        discount = t.actualAmount;
      }
      else if (t.percent != null && t.percent.signum() > 0)
      {
        final BigDecimal base = t.basisAmount != null ? t.basisAmount : amount;
        discount = base.multiply(t.percent).divide(BigDecimal.valueOf(100));
      }

      if (discount == null || discount.signum() <= 0)
        continue;

      discount = discount.setScale(2,RoundingMode.HALF_UP);
      if (discount.compareTo(amount) >= 0)
      {
        Logger.warn("discount " + discount + " not lower than amount " + amount + " - will be ignored");
        continue;
      }

      if (best == null || discount.compareTo(best.discount) > 0)
        best = new XRechnungSkonto(t.percent,discount,Date.from(deadline.atStartOfDay(ZoneId.systemDefault()).toInstant()));
    }

    return best;
  }

  /**
   * Konvertiert das Datum in ein LocalDate.
   * @param d das Datum.
   * @return das LocalDate.
   */
  private static LocalDate local(Date d)
  {
    return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
  }

  /**
   * Parst den Text als Dezimalzahl.
   * @param s der Text.
   * @return die Zahl oder NULL.
   */
  private static BigDecimal decimal(String s)
  {
    if (s == null || s.isBlank())
      return null;
    try
    {
      return new BigDecimal(s.trim().replace(',','.'));
    }
    catch (Exception e)
    {
      Logger.error("unable to parse '" + s + "' as decimal");
      return null;
    }
  }

  /**
   * Parst den Text als Datum.
   * @param s der Text.
   * @return das Datum oder NULL.
   */
  private static Date date(String s)
  {
    if (s == null || s.isBlank())
      return null;
    try
    {
      s = s.trim();
      final DateFormat df = new SimpleDateFormat(s.contains("-") ? "yyyy-MM-dd" : "yyyyMMdd");
      return df.parse(s);
    }
    catch (Exception e)
    {
      Logger.error("unable to parse '" + s + "' as date");
      return null;
    }
  }
}
