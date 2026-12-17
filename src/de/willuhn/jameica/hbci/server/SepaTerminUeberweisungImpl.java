package de.willuhn.jameica.hbci.server;

import java.rmi.RemoteException;
import java.util.Date;

import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.util.StringUtils;
import de.willuhn.util.ApplicationException;

/** Persistenz einer bankseitigen SEPA-Terminzahlung. */
public class SepaTerminUeberweisungImpl extends AbstractHibiscusTransferImpl implements SepaTerminUeberweisung
{
  public SepaTerminUeberweisungImpl() throws RemoteException { super(); }
  protected String getTableName() { return "sepaterminueberweisung"; }
  public String getPrimaryAttribute() { return "zweck"; }

  public Date getTermin() throws RemoteException { return (Date) getAttribute("termin"); }
  public void setTermin(Date date) throws RemoteException { setAttribute("termin",date); }
  public String getOrderID() throws RemoteException { return (String) getAttribute("orderid"); }
  public void setOrderID(String id) throws RemoteException { setAttribute("orderid",id); }
  public boolean isActive() throws RemoteException
  {
    return Integer.valueOf(1).equals(getAttribute("bank_record")) || StringUtils.isNotBlank(getOrderID());
  }
  public String getGegenkontoBLZ() throws RemoteException { return (String) getAttribute("empfaenger_bic"); }
  public void setGegenkontoBLZ(String bic) throws RemoteException { setAttribute("empfaenger_bic",bic); }
  public String getEndtoEndId() throws RemoteException { return (String) getAttribute("endtoendid"); }
  public void setEndtoEndId(String id) throws RemoteException { setAttribute("endtoendid",id); }
  public String getPmtInfId() throws RemoteException { return (String) getAttribute("pmtinfid"); }
  public void setPmtInfId(String id) throws RemoteException { setAttribute("pmtinfid",id); }
  public String getPurposeCode() throws RemoteException { return (String) getAttribute("purposecode"); }
  public void setPurposeCode(String code) throws RemoteException { setAttribute("purposecode",code); }
  public boolean canChange() throws RemoteException { return hasBankID() && Integer.valueOf(1).equals(getAttribute("canchange")); }
  public boolean canDelete() throws RemoteException { return hasBankID() && Integer.valueOf(1).equals(getAttribute("candelete")); }
  private boolean hasBankID() throws RemoteException
  {
    String id = getOrderID();
    return StringUtils.isNotBlank(id) && !"9999999999".equals(id.trim()) &&
        !Integer.valueOf(1).equals(getAttribute("uncertain"));
  }
  public void setChangable(boolean b) throws RemoteException { setAttribute("canchange",Integer.valueOf(b ? 1 : 0)); }
  public void setDeletable(boolean b) throws RemoteException { setAttribute("candelete",Integer.valueOf(b ? 1 : 0)); }
  public void setBankRecord(boolean b) throws RemoteException { setAttribute("bank_record",Integer.valueOf(b ? 1 : 0)); }
  public void markBankEditConfirmed(String newOrderID, boolean uncertain) throws RemoteException
  {
    if (!uncertain)
      setOrderID(newOrderID);
    setAttribute("uncertain",Integer.valueOf(uncertain ? 1 : 0));
    setChangable(false);
    setDeletable(false);
  }

  protected void insertCheck() throws ApplicationException
  {
    try
    {
      if (getKonto() == null || getKonto().isNewObject() || getTermin() == null ||
          StringUtils.isBlank(getGegenkontoNummer()) || StringUtils.isBlank(getGegenkontoName()) ||
          !Double.isFinite(getBetrag()) || getBetrag() <= 0)
        throw new ApplicationException("Unvollstaendige SEPA-Terminzahlung");
    }
    catch (RemoteException e)
    {
      throw new ApplicationException(e);
    }
  }
}
