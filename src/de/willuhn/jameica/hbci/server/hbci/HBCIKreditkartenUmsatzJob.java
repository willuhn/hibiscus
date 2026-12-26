/**********************************************************************
 *
 * Copyright (c) 2026 Franz Bettag
 * All rights reserved.
 *
 * This software is copyrighted work licensed under the terms of the
 * Jameica License.  Please consult the file "LICENSE" for details.
 *
 **********************************************************************/

package de.willuhn.jameica.hbci.server.hbci;

import java.rmi.RemoteException;
import java.sql.Date;
import java.time.LocalDate;

import de.willuhn.datasource.rmi.DBIterator;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.HBCIProperties;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.KontoType;
import de.willuhn.jameica.hbci.rmi.Umsatz;
import de.willuhn.jameica.hbci.server.BPDUtil;
import de.willuhn.jameica.hbci.server.BPDUtil.Query;
import de.willuhn.jameica.hbci.server.BPDUtil.Support;
import de.willuhn.jameica.system.Application;
import de.willuhn.logging.Logger;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.TypedProperties;

/**
 * Job fuer den Abruf von Kreditkartenumsaetzen per DKKKU oder HKKKU (FinTS G112).
 */
public class HBCIKreditkartenUmsatzJob extends HBCIUmsatzJob
{
  /**
   * Standardwert fuer die maximale Anzahl Eintraege pro Antwort.
   */
  public final static int DEFAULT_MAX_ENTRIES = 999;

  private final boolean hkkku;

  /**
   * Prueft, ob fuer das Konto Kreditkartenumsaetze per HKKKU oder DKKKU abgerufen werden koennen.
   * @param konto das Konto.
   * @return true, wenn es ein Kreditkartenkonto ist und die Bank einen der Geschaeftsvorfaelle anbietet.
   * @throws RemoteException
   */
  public static boolean isSupported(Konto konto) throws RemoteException
  {
    return getCardSupport(konto,Query.KreditkartenUmsatzHK) != null || getCardSupport(konto,Query.KreditkartenUmsatzDK) != null;
  }

  /**
   * ct.
   * Verwendet HKKKU (FinTS G112), wenn die Bank es anbietet, sonst DKKKU.
   * @param konto das Kreditkartenkonto.
   * @throws ApplicationException
   * @throws RemoteException
   */
  public HBCIKreditkartenUmsatzJob(Konto konto) throws ApplicationException, RemoteException
  {
    super(konto);

    Support support = getCardSupport(konto,Query.KreditkartenUmsatzHK);
    this.hkkku = support != null;
    if (support == null)
      support = getCardSupport(konto,Query.KreditkartenUmsatzDK);
    if (support == null)
      throw new ApplicationException(i18n.tr("Kreditkartenums\u00e4tze werden f\u00fcr dieses Konto nicht unterst\u00fctzt"));

    TypedProperties bpd = support.getBpd();
    int timeRange = bpd != null ? bpd.getInt("timerange",0) : 0;
    boolean canMaxEntries = bpd != null && bpd.getBoolean("canmaxentries",false);

    final LocalDate today = LocalDate.now();

    String cardNumber = konto.getKontonummer();
    if (cardNumber == null || cardNumber.isBlank())
      throw new ApplicationException(i18n.tr("Das Kreditkartenkonto besitzt keine Kartennummer"));

    setJobParam("cardnumber",cardNumber);
    String cardSubNumber = konto.getUnterkonto();
    if (cardSubNumber != null && !cardSubNumber.isBlank())
      setJobParam("cardsubnumber",cardSubNumber);

    // Ab der letzten gespeicherten Buchung statt ab dem Saldodatum: Der
    // Kartensaldo kommt per HKKKS separat, sein Datum sagt nichts darueber,
    // bis wann die Umsaetze vorliegen. Ohne Buchung der ganze Zeitraum.
    LocalDate effectiveFrom = getLastBooking(konto);
    if (effectiveFrom != null)
    {
      // Wie in HBCIUmsatzJob. Kartenumsaetze werden oft erst Tage spaeter
      // mit aelterem Buchungsdatum geliefert, dafuer z.B. -7.
      int offset = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getSettings().getInt("umsatz.startdate.offset",0);
      if (offset != 0)
      {
        Logger.info("using custom offset for startdate: " + offset);
        effectiveFrom = effectiveFrom.plusDays(offset);
      }
    }

    int days = timeRange > 0 ? timeRange : HBCIProperties.UMSATZ_DEFAULT_DAYS;
    LocalDate earliest = today.minusDays(days);
    if (effectiveFrom == null || effectiveFrom.isBefore(earliest))
      effectiveFrom = earliest;
    if (effectiveFrom.isAfter(today))
      effectiveFrom = today;
    Logger.info("credit card startdate: " + effectiveFrom);

    // DKKKU uses these fields in the actual bank request. Filtering the
    // Hibiscus database after the request would not trigger a backfill.
    setJobParam("startdate",Date.valueOf(effectiveFrom));
    setJobParam("enddate",Date.valueOf(today));
    if (canMaxEntries)
      setJobParam("maxentries",DEFAULT_MAX_ENTRIES);
  }

  /**
   * Liefert das Datum der neuesten gebuchten (nicht vorgemerkten) Buchung.
   * @param konto das Konto.
   * @return das Datum oder NULL, wenn es noch keine gibt.
   * @throws RemoteException
   */
  private static LocalDate getLastBooking(Konto konto) throws RemoteException
  {
    DBIterator<Umsatz> it = konto.getUmsaetze(); // neueste zuerst
    while (it.hasNext())
    {
      Umsatz u = it.next();
      if (!u.hasFlag(Umsatz.FLAG_NOTBOOKED) && u.getDatum() != null)
        return new Date(u.getDatum().getTime()).toLocalDate();
    }
    return null;
  }

  /**
   * Liefert den Support fuer einen Kreditkarten-Geschaeftsvorfall.
   * @param konto das Konto.
   * @param query der Geschaeftsvorfall.
   * @return der Support oder NULL, wenn es kein Kreditkartenkonto ist oder die Bank den
   * Geschaeftsvorfall fuer das Konto nicht anbietet.
   * @throws RemoteException
   */
  static Support getCardSupport(Konto konto, Query query) throws RemoteException
  {
    if (!isCreditCardAccount(konto))
      return null;

    Support support = BPDUtil.getSupport(konto,query);
    return support != null && support.isSupported() ? support : null;
  }

  private static boolean isCreditCardAccount(Konto konto) throws RemoteException
  {
    if (konto == null)
      return false;

    KontoType type = KontoType.find(konto.getAccountType());
    if (type == KontoType.KREDITKARTE)
      return true;

    // Einige Institute liefern fuer Kartenkonten keinen Kontotyp. Eine
    // Kartennummer hat mindestens 12 Stellen, nationale Kontonummern hoechstens 10.
    String number = konto.getKontonummer();
    if (number == null)
      return false;
    number = number.replace(" ","").replace("-","");
    return number.matches("[0-9]{12,19}");
  }

  /**
   * @see de.willuhn.jameica.hbci.server.hbci.AbstractHBCIJob#getIdentifier()
   */
  @Override
  public String getIdentifier()
  {
    return hkkku ? "KreditkartenUmsatzHK" : "KreditkartenUmsatzDK";
  }
}
