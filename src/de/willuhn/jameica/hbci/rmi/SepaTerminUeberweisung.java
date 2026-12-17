package de.willuhn.jameica.hbci.rmi;

import java.rmi.RemoteException;
import java.util.Date;

/**
 * Eine bei der Bank vorgemerkte SEPA-Einzel-Terminzahlung.
 * Gegenkonto-Nummer und -BLZ enthalten IBAN und BIC.
 */
public interface SepaTerminUeberweisung extends HibiscusTransfer, SepaPayment, SepaBooking
{
  /**
   * Liefert den Ausfuehrungstermin.
   * @return der Ausfuehrungstermin.
   * @throws RemoteException
   */
  public Date getTermin() throws RemoteException;

  /**
   * Legt den Ausfuehrungstermin fest.
   * @param termin der Ausfuehrungstermin.
   * @throws RemoteException
   */
  public void setTermin(Date termin) throws RemoteException;

  /**
   * Liefert die von der Bank vergebene Auftragsnummer.
   * @return die Auftragsnummer oder NULL, wenn keine vorliegt.
   * @throws RemoteException
   */
  public String getOrderID() throws RemoteException;

  /**
   * Speichert die von der Bank vergebene Auftragsnummer.
   * @param id die Auftragsnummer.
   * @throws RemoteException
   */
  public void setOrderID(String id) throws RemoteException;

  /**
   * Prueft, ob der Auftrag bei der Bank vorliegt.
   * @return true, wenn der Auftrag bei der Bank vorliegt.
   * @throws RemoteException
   */
  public boolean isActive() throws RemoteException;

  /**
   * Liefert true, wenn die Bank den eindeutig zugeordneten Auftrag aendern laesst.
   * @return true, wenn der Auftrag geaendert werden darf.
   * @throws RemoteException
   */
  public boolean canChange() throws RemoteException;

  /**
   * Liefert true, wenn die Bank den eindeutig zugeordneten Auftrag loeschen laesst.
   * @return true, wenn der Auftrag geloescht werden darf.
   * @throws RemoteException
   */
  public boolean canDelete() throws RemoteException;

  /**
   * Verbucht intern eine von der Bank bestaetigte Aenderung.
   * @param newOrderID die neue Auftragsnummer.
   * @param uncertain true, wenn die Auftragszuordnung erneut abgerufen werden muss.
   * @throws RemoteException
   */
  public void markBankEditConfirmed(String newOrderID, boolean uncertain) throws RemoteException;
}
