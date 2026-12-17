package de.willuhn.jameica.hbci.server;

import java.rmi.RemoteException;
import java.util.Date;

import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.util.StringUtils;
import de.willuhn.jameica.system.Application;
import de.willuhn.util.ApplicationException;
import de.willuhn.util.I18N;

/**
 * Implementierung einer bankseitigen SEPA-Termin-Ueberweisung.
 */
public class SepaTerminUeberweisungImpl extends AbstractHibiscusTransferImpl implements SepaTerminUeberweisung
{
  private static final I18N i18n = Application.getPluginLoader().getPlugin(HBCI.class).getResources().getI18N();

  /**
   * ct.
   * @throws RemoteException
   */
  public SepaTerminUeberweisungImpl() throws RemoteException
  {
    super();
  }

  /**
   * @see de.willuhn.datasource.db.AbstractDBObject#getTableName()
   */
  protected String getTableName()
  {
    return "sepaterminueberweisung";
  }

  /**
   * @see de.willuhn.datasource.rmi.DBObject#getPrimaryAttribute()
   */
  public String getPrimaryAttribute()
  {
    return "zweck";
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#getTermin()
   */
  public Date getTermin() throws RemoteException
  {
    return (Date) getAttribute("termin");
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#setTermin(java.util.Date)
   */
  public void setTermin(Date date) throws RemoteException
  {
    setAttribute("termin",date);
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#getOrderID()
   */
  public String getOrderID() throws RemoteException
  {
    return (String) getAttribute("orderid");
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#setOrderID(java.lang.String)
   */
  public void setOrderID(String id) throws RemoteException
  {
    setAttribute("orderid",id);
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#isActive()
   */
  public boolean isActive() throws RemoteException
  {
    return Integer.valueOf(1).equals(getAttribute("bank_record")) || StringUtils.isNotBlank(getOrderID());
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.HibiscusTransfer#getGegenkontoBLZ()
   */
  public String getGegenkontoBLZ() throws RemoteException
  {
    return (String) getAttribute("empfaenger_bic");
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.HibiscusTransfer#setGegenkontoBLZ(java.lang.String)
   */
  public void setGegenkontoBLZ(String bic) throws RemoteException
  {
    setAttribute("empfaenger_bic",bic);
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaBooking#getEndtoEndId()
   */
  public String getEndtoEndId() throws RemoteException
  {
    return (String) getAttribute("endtoendid");
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaBooking#setEndtoEndId(java.lang.String)
   */
  public void setEndtoEndId(String id) throws RemoteException
  {
    setAttribute("endtoendid",id);
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaPayment#getPmtInfId()
   */
  public String getPmtInfId() throws RemoteException
  {
    return (String) getAttribute("pmtinfid");
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaPayment#setPmtInfId(java.lang.String)
   */
  public void setPmtInfId(String id) throws RemoteException
  {
    setAttribute("pmtinfid",id);
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaBooking#getPurposeCode()
   */
  public String getPurposeCode() throws RemoteException
  {
    return (String) getAttribute("purposecode");
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaBooking#setPurposeCode(java.lang.String)
   */
  public void setPurposeCode(String code) throws RemoteException
  {
    setAttribute("purposecode",code);
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#canChange()
   */
  public boolean canChange() throws RemoteException
  {
    return this.hasBankID() && Integer.valueOf(1).equals(getAttribute("canchange"));
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#canDelete()
   */
  public boolean canDelete() throws RemoteException
  {
    return this.hasBankID() && Integer.valueOf(1).equals(getAttribute("candelete"));
  }

  /**
   * Prueft, ob eine eindeutige Bank-Auftragsnummer vorliegt.
   * @return true, wenn die Bank-Auftragsnummer verwendbar ist.
   * @throws RemoteException
   */
  private boolean hasBankID() throws RemoteException
  {
    String id = getOrderID();
    return StringUtils.isNotBlank(id) && !"9999999999".equals(id.trim()) &&
        !Integer.valueOf(1).equals(getAttribute("uncertain"));
  }

  /**
   * Legt fest, ob der Auftrag der Bank zufolge aenderbar ist.
   * @param b true, wenn die Bank den Auftrag aendern laesst.
   * @throws RemoteException
   */
  public void setChangable(boolean b) throws RemoteException
  {
    setAttribute("canchange",Integer.valueOf(b ? 1 : 0));
  }

  /**
   * Legt fest, ob der Auftrag der Bank zufolge loeschbar ist.
   * @param b true, wenn die Bank den Auftrag loeschen laesst.
   * @throws RemoteException
   */
  public void setDeletable(boolean b) throws RemoteException
  {
    setAttribute("candelete",Integer.valueOf(b ? 1 : 0));
  }

  /**
   * Kennzeichnet den Auftrag als Bestandteil des Bankbestands.
   * @param b true, wenn der Auftrag von der Bank geliefert wurde.
   * @throws RemoteException
   */
  public void setBankRecord(boolean b) throws RemoteException
  {
    setAttribute("bank_record",Integer.valueOf(b ? 1 : 0));
  }

  /**
   * @see de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung#markBankEditConfirmed(java.lang.String, boolean)
   */
  public void markBankEditConfirmed(String newOrderID, boolean uncertain) throws RemoteException
  {
    if (!uncertain)
      setOrderID(newOrderID);
    setAttribute("uncertain",Integer.valueOf(uncertain ? 1 : 0));
    setChangable(false);
    setDeletable(false);
  }

  /**
   * @see de.willuhn.datasource.db.AbstractDBObject#insertCheck()
   */
  protected void insertCheck() throws ApplicationException
  {
    try
    {
      if (getKonto() == null || getKonto().isNewObject() || getTermin() == null ||
          StringUtils.isBlank(getGegenkontoNummer()) || StringUtils.isBlank(getGegenkontoName()) ||
          !Double.isFinite(getBetrag()) || getBetrag() <= 0)
        throw new ApplicationException(i18n.tr("Unvollstaendige SEPA-Terminzahlung"));
    }
    catch (RemoteException e)
    {
      throw new ApplicationException(e);
    }
  }
}
