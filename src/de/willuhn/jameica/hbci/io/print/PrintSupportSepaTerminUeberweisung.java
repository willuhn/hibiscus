package de.willuhn.jameica.hbci.io.print;

import java.rmi.RemoteException;
import java.util.Date;

import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.HBCIProperties;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.VerwendungszweckUtil;
import de.willuhn.logging.Logger;
import de.willuhn.util.ApplicationException;
import net.sf.paperclips.DefaultGridLook;
import net.sf.paperclips.EmptyPrint;
import net.sf.paperclips.GridPrint;
import net.sf.paperclips.LineBreakPrint;
import net.sf.paperclips.Print;
import net.sf.paperclips.TextPrint;

/** Druck-Support fuer eine bankseitige SEPA-Terminzahlung. */
public class PrintSupportSepaTerminUeberweisung extends AbstractPrintSupport
{
  private final SepaTerminUeberweisung transfer;

  public PrintSupportSepaTerminUeberweisung(SepaTerminUeberweisung transfer)
  {
    this.transfer = transfer;
  }

  @Override
  Print printContent() throws ApplicationException
  {
    if (transfer == null)
      throw new ApplicationException(i18n.tr("Bitte wählen Sie einen Auftrag aus"));

    try
    {
      Konto konto = transfer.getKonto();
      GridPrint table = new GridPrint("l:p:n, l:d:g",new DefaultGridLook(5,5));
      table.add(new TextPrint(i18n.tr("Konto"),fontNormal));
      table.add(new TextPrint(notNull(konto != null ? konto.getLongName() : null),fontNormal));
      table.add(new TextPrint("IBAN",fontNormal));
      table.add(new TextPrint(notNull(konto != null ? HBCIProperties.formatIban(konto.getIban()) : null),fontNormal));
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      table.add(new TextPrint(i18n.tr("Gegenkonto"),fontNormal));
      table.add(new TextPrint(notNull(transfer.getGegenkontoName()),fontBold));
      table.add(new EmptyPrint());
      table.add(new TextPrint(i18n.tr("IBAN: {0}\nBIC: {1}",
          notNull(HBCIProperties.formatIban(transfer.getGegenkontoNummer())),
          notNull(transfer.getGegenkontoBLZ())),fontNormal));
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      table.add(new TextPrint(i18n.tr("Verwendungszweck"),fontNormal));
      table.add(new TextPrint(notNull(VerwendungszweckUtil.toString(transfer,"\n")),fontNormal));
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      String currency = konto != null ? konto.getWaehrung() : HBCIProperties.CURRENCY_DEFAULT_DE;
      table.add(new TextPrint(i18n.tr("Betrag"),fontNormal));
      table.add(new TextPrint(HBCI.DECIMALFORMAT.format(transfer.getBetrag()) + " " + currency,fontBold));
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      Date date = transfer.getTermin();
      table.add(new TextPrint(i18n.tr("Ausführungstermin"),fontNormal));
      table.add(new TextPrint(date != null ? HBCI.DATEFORMAT.format(date) : "-",fontNormal));
      table.add(new TextPrint(i18n.tr("Auftragsnummer"),fontNormal));
      table.add(new TextPrint(notNull(transfer.getOrderID()),fontNormal));
      return table;
    }
    catch (RemoteException e)
    {
      Logger.error("unable to print scheduled transfer",e);
      throw new ApplicationException(i18n.tr("Druck fehlgeschlagen: {0}",e.getMessage()),e);
    }
  }

  @Override
  String getTitle() throws ApplicationException
  {
    return i18n.tr("Bankseitige SEPA-Terminüberweisung");
  }
}
