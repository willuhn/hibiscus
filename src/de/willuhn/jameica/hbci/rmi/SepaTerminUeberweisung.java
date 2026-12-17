package de.willuhn.jameica.hbci.rmi;

import java.rmi.RemoteException;
import java.util.Date;

/**
 * Eine bei der Bank vorgemerkte SEPA-Einzel-Terminzahlung.
 * Gegenkonto-Nummer und -BLZ enthalten IBAN und BIC.
 */
public interface SepaTerminUeberweisung extends HibiscusTransfer, SepaPayment, SepaBooking
{
  public Date getTermin() throws RemoteException;
  public void setTermin(Date termin) throws RemoteException;
  public String getOrderID() throws RemoteException;
  public void setOrderID(String id) throws RemoteException;
  public boolean isActive() throws RemoteException;
  public boolean canChange() throws RemoteException;
  public boolean canDelete() throws RemoteException;

  /** Interne Ergebnisverbuchung nach einer bestaetigten Bankaenderung. */
  public void markBankEditConfirmed(String newOrderID, boolean uncertain) throws RemoteException;
}
