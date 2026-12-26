/**********************************************************************
 *
 * Copyright (c) 2004 Olaf Willuhn
 * All rights reserved.
 * 
 * This software is copyrighted work licensed under the terms of the
 * Jameica License.  Please consult the file "LICENSE" for details. 
 *
 **********************************************************************/
package de.willuhn.jameica.hbci.rmi;

import java.rmi.RemoteException;




/**
 * Bildet eine Auslands-Ueberweisung ab.
 */
public interface AuslandsUeberweisung extends BaseUeberweisung, Duplicatable, SepaPayment, SepaBooking
{
  /**
   * Liefert die bankseitige Auftragsnummer, sofern der Auftrag vorgemerkt ist.
   * @return die Auftragsnummer oder null.
   * @throws RemoteException
   */
  public String getOrderID() throws RemoteException;

  /**
   * Speichert die bankseitige Auftragsnummer.
   * @param id die Auftragsnummer oder null.
   * @throws RemoteException
   */
  public void setOrderID(String id) throws RemoteException;

  /**
   * Prueft, ob die Bank die Aenderung des zuletzt abgerufenen Auftrags erlaubt.
   * @return true, wenn eine Aenderung moeglich ist.
   * @throws RemoteException
   */
  public boolean canChange() throws RemoteException;

  /**
   * Prueft, ob die Bank die Loeschung des zuletzt abgerufenen Auftrags erlaubt.
   * @return true, wenn eine Loeschung moeglich ist.
   * @throws RemoteException
   */
  public boolean canDelete() throws RemoteException;

  /**
   * Speichert die Vergleichswerte eines Bearbeitungsentwurfs ausschliesslich im Speicher.
   * @param baseline die urspruenglichen Bankwerte.
   * @throws RemoteException
   */
  public void setBankBaseline(java.util.Map<String,String> baseline) throws RemoteException;

  /**
   * Liefert die Vergleichswerte eines Bearbeitungsentwurfs.
   * @return die Vergleichswerte oder null.
   * @throws RemoteException
   */
  public java.util.Map<String,String> getBankBaseline() throws RemoteException;

  /**
   * Speichert einen abgerufenen Bankbestand ohne erneute Eingabepruefung.
   * @throws RemoteException
   * @throws de.willuhn.util.ApplicationException
   */
  public void storeBankSnapshot() throws RemoteException, de.willuhn.util.ApplicationException;

  /**
   * Prueft, ob es sich um einen bankseitige Termin-Ueberweisung handelt.
   * @return true, wenn es eine bankseitige Termin-Ueberweisung ist.
   * @throws RemoteException
   */
  public boolean isTerminUeberweisung() throws RemoteException;
  
  /**
   * Legt fest, ob es sich um eine bankseitige Termin-Ueberweisung handelt.
   * @param termin true, wenn es eine bankseitige Terminueberweisung sein soll.
   * @throws RemoteException
   */
  public void setTerminUeberweisung(boolean termin) throws RemoteException;
  
  /**
   * Prueft, ob es sich um einen bankinterne Umbuchung handelt.
   * @return true, wenn es eine bankinterne Umbuchung ist.
   * @throws RemoteException
   */
  public boolean isUmbuchung() throws RemoteException;
  
  /**
   * Legt fest, ob es sich um eine bankinterne Umbuchung handelt.
   * @param b true, wenn es eine bankinterne Umbuchung sein soll.
   * @throws RemoteException
   */
  public void setUmbuchung(boolean b) throws RemoteException;
  
  /**
   * Prueft, ob es eine Echtzeitueberweisung ist.
   * @return true, wenn es eine Echtzeitueberweisung ist.
   * @throws RemoteException
   */
  public boolean isInstantPayment() throws RemoteException;
  
  /**
   * Legt fest, ob es eine Echtzeitueberweisung ist.
   * @param b true, wenn es eine Echtzeitueberweisung ist.
   * @throws RemoteException
   */
  public void setInstantPayment(boolean b) throws RemoteException;
  
}
