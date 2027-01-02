/**********************************************************************
 *
 * Copyright (c) 2004 Olaf Willuhn
 * All rights reserved.
 * 
 * This software is copyrighted work licensed under the terms of the
 * Jameica License.  Please consult the file "LICENSE" for details. 
 *
 **********************************************************************/

package de.willuhn.jameica.hbci.gui.parts;

import java.rmi.RemoteException;
import java.util.Date;

import de.willuhn.datasource.rmi.DBIterator;
import de.willuhn.jameica.gui.Action;
import de.willuhn.jameica.gui.formatter.CurrencyFormatter;
import de.willuhn.jameica.gui.formatter.DateFormatter;
import de.willuhn.jameica.gui.parts.Column;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.HBCIProperties;
import de.willuhn.jameica.hbci.gui.formatter.IbanFormatter;
import de.willuhn.jameica.hbci.gui.parts.columns.AusgefuehrtColumn;
import de.willuhn.jameica.hbci.gui.parts.columns.KontoColumn;
import de.willuhn.jameica.hbci.rmi.AuslandsUeberweisung;
import de.willuhn.jameica.hbci.rmi.Terminable;
import de.willuhn.logging.Logger;

/**
 * Implementierung einer fix und fertig vorkonfigurierten Liste mit Auslandsueberweisungen.
 */
public class AuslandsUeberweisungList extends AbstractTransferList
{

  /**
   * @param action
   * @throws RemoteException
   */
  public AuslandsUeberweisungList(Action action) throws RemoteException
  {
    super(action);
    setContextMenu(new de.willuhn.jameica.hbci.gui.menus.AuslandsUeberweisungList());
  }

  /**
   * @see de.willuhn.jameica.hbci.gui.parts.AbstractTransferList#initColums()
   */
  protected void initColums()
  {
    addColumn(new KontoColumn());
    addColumn(i18n.tr("Gegenkonto Inhaber"),"empfaenger_name");
    addColumn(i18n.tr("Gegenkonto IBAN"),"empfaenger_konto",new IbanFormatter());
    addColumn(i18n.tr("Gegenkonto BIC"),"empfaenger_bic");
    addColumn(i18n.tr("Verwendungszweck"),"zweck");
    addColumn(i18n.tr("Betrag"),"betrag", new CurrencyFormatter(HBCIProperties.CURRENCY_DEFAULT_DE,HBCI.DECIMALFORMAT));
    addColumn(i18n.tr("Termin"),"termin", new DateFormatter(HBCI.DATEFORMAT),false,Column.ALIGN_RIGHT);
    addColumn(i18n.tr("Auftragstyp"),"auftragstyp.description");
    AusgefuehrtColumn status = new AusgefuehrtColumn()
    {
      @Override
      public String getFormattedValue(Object value, Object context)
      {
        if (!(context instanceof AuslandsUeberweisung))
          return super.getFormattedValue(value,context);
        try
        {
          AuslandsUeberweisung u = (AuslandsUeberweisung) context;
          if (Boolean.parseBoolean(u.getMeta("transfer.bank.refresh",null)))
            return i18n.tr("Bei der Bank eingereicht (Abruf erforderlich)");
          if (u.getOrderID() != null || u.getMeta("transfer.bank.anonymous",null) != null)
            return i18n.tr("Bei der Bank vorgemerkt");
          if (Boolean.parseBoolean(u.getMeta("transfer.bank.missing",null)))
            return i18n.tr("Nicht mehr bei der Bank");
          if (Boolean.parseBoolean(u.getMeta("transfer.bank.submitted",null)))
            return i18n.tr("Bei der Bank eingereicht (Abruf erforderlich)");
          if (!u.ausgefuehrt())
            return i18n.tr("Offen (lokal)");
        }
        catch (RemoteException e)
        {
          Logger.error("unable to determine transfer status",e);
        }
        return super.getFormattedValue(value,context);
      }
    };
    status.setName(i18n.tr("Status"));
    addColumn(status);
  }

  /**
   * @see de.willuhn.jameica.hbci.gui.parts.AbstractTransferList#getObjectType()
   */
  protected Class getObjectType()
  {
    return AuslandsUeberweisung.class;
  }

  @Override
  protected boolean isCompleted(Terminable order) throws RemoteException
  {
    AuslandsUeberweisung u = (AuslandsUeberweisung) order;
    return u.ausgefuehrt() && u.getOrderID() == null && u.getMeta("transfer.bank.anonymous",null) == null &&
        (!Boolean.parseBoolean(u.getMeta("transfer.bank.submitted",null)) ||
         Boolean.parseBoolean(u.getMeta("transfer.bank.missing",null)));
  }

  @Override
  protected String getPendingFilter()
  {
    return "(ausgefuehrt = 0 or exists (select 1 from property where "
        + "name = concat('meta.aueberweisung.',aueberweisung.id,'.transfer.bank.orderid') or "
        + "name = concat('meta.aueberweisung.',aueberweisung.id,'.transfer.bank.anonymous')) or "
        + "(exists (select 1 from property where name = concat('meta.aueberweisung.',aueberweisung.id,'.transfer.bank.submitted')) "
        + "and not exists (select 1 from property where name = concat('meta.aueberweisung.',aueberweisung.id,'.transfer.bank.missing'))))";
  }

  /**
   * @see de.willuhn.jameica.hbci.gui.parts.AbstractTransferList#getList(java.lang.Object, java.util.Date, java.util.Date, java.lang.String)
   */
  protected DBIterator getList(Object konto, Date from, Date to, String text) throws RemoteException
  {
    DBIterator list = super.getList(konto, from, to, text);
    if (text != null && text.length() > 0)
    {
      String s = "%" + text.toLowerCase() + "%";
      list.addFilter("(LOWER(empfaenger_konto) like ? or LOWER(empfaenger_name) like ? or LOWER(zweck) like ?)", s, s, s);
    }
    
    return list;
  }
}
