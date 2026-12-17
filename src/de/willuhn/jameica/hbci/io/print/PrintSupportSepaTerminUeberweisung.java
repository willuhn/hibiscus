package de.willuhn.jameica.hbci.io.print;

import java.rmi.RemoteException;
import java.util.Date;

import net.sf.paperclips.DefaultGridLook;
import net.sf.paperclips.EmptyPrint;
import net.sf.paperclips.GridPrint;
import net.sf.paperclips.LineBreakPrint;
import net.sf.paperclips.Print;
import net.sf.paperclips.TextPrint;
import de.willuhn.jameica.hbci.HBCI;
import de.willuhn.jameica.hbci.HBCIProperties;
import de.willuhn.jameica.hbci.rmi.Konto;
import de.willuhn.jameica.hbci.rmi.SepaTerminUeberweisung;
import de.willuhn.jameica.hbci.server.VerwendungszweckUtil;
import de.willuhn.logging.Logger;
import de.willuhn.util.ApplicationException;

/**
 * Druck-Support fuer SEPA-Termin-Ueberweisungen.
 */
public class PrintSupportSepaTerminUeberweisung extends AbstractPrintSupport
{
  private final SepaTerminUeberweisung transfer;

  /**
   * ct.
   * @param transfer der zu druckende Auftrag.
   */
  public PrintSupportSepaTerminUeberweisung(SepaTerminUeberweisung transfer)
  {
    this.transfer = transfer;
  }

  @Override
  Print printContent() throws ApplicationException
  {
    if (this.transfer == null)
      throw new ApplicationException(i18n.tr("Bitte wählen Sie einen Auftrag aus"));

    try
    {
      SepaTerminUeberweisung a = this.transfer;
      Konto k                 = a.getKonto();

      // Die eigentliche Tabelle mit den Werten
      DefaultGridLook look = new DefaultGridLook(5,5);
      GridPrint table = new GridPrint("l:p:n, l:d:g",look);

      // Konto
      table.add(new TextPrint(i18n.tr("Konto"),fontNormal));
      table.add(new TextPrint(notNull(k != null ? k.getLongName() : null),fontNormal));
      table.add(new TextPrint(i18n.tr("IBAN"),fontNormal));
      table.add(new TextPrint(notNull(k != null ? HBCIProperties.formatIban(k.getIban()) : null),fontNormal));

      // Leerzeile
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      // Empfaenger
      {
        table.add(new TextPrint(i18n.tr("Gegenkonto"),fontNormal));
        table.add(new TextPrint(notNull(a.getGegenkontoName()),fontBold));
        table.add(new EmptyPrint());
        table.add(new TextPrint(i18n.tr("IBAN: {0}\nBIC: {1}",
            notNull(HBCIProperties.formatIban(a.getGegenkontoNummer())),
            notNull(a.getGegenkontoBLZ())),fontNormal));
      }

      // Leerzeile
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      // Verwendungszweck
      {
        String usage = VerwendungszweckUtil.toString(a,"\n");
        table.add(new TextPrint(i18n.tr("Verwendungszweck"),fontNormal));
        table.add(new TextPrint(notNull(usage),fontNormal));
      }

      // Leerzeile
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      // Betrag
      {
        double betrag = a.getBetrag();
        String curr = k != null ? k.getWaehrung() : HBCIProperties.CURRENCY_DEFAULT_DE;

        table.add(new TextPrint(i18n.tr("Betrag"),fontNormal));
        table.add(new TextPrint(HBCI.DECIMALFORMAT.format(betrag) + " " + curr,fontBold));
      }

      // Leerzeile
      table.add(new LineBreakPrint(fontNormal));
      table.add(new LineBreakPrint(fontNormal));

      // Der Rest
      {
        Date termin = a.getTermin();
        table.add(new TextPrint(i18n.tr("Ausführungstermin"),fontNormal));
        table.add(new TextPrint(termin != null ? HBCI.DATEFORMAT.format(termin) : "-",fontNormal));
        table.add(new TextPrint(i18n.tr("Auftragsnummer"),fontNormal));
        table.add(new TextPrint(notNull(a.getOrderID()),fontNormal));
      }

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
