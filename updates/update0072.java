import java.util.Arrays;
import java.util.List;

import de.willuhn.jameica.hbci.rmi.DBSupport;
import de.willuhn.jameica.hbci.server.AbstractUpdate;
import de.willuhn.jameica.hbci.server.DBSupportH2Impl;
import de.willuhn.jameica.hbci.server.DBSupportMySqlImpl;
import de.willuhn.jameica.hbci.server.DBSupportPostgreSQLImpl;

/**
 * Tabelle fuer bankseitige SEPA-Einzel-Terminzahlungen.
 */
public class update0072 extends AbstractUpdate
{
  /**
   * @see de.willuhn.jameica.hbci.server.AbstractUpdate#getStatements(java.lang.Class)
   */
  @Override
  protected List<String> getStatements(Class<? extends DBSupport> driver)
  {
    String id;
    if (driver == DBSupportH2Impl.class)
      id = "id IDENTITY(1) PRIMARY KEY";
    else if (driver == DBSupportMySqlImpl.class)
      id = "id int AUTO_INCREMENT PRIMARY KEY";
    else if (driver == DBSupportPostgreSQLImpl.class)
      id = "id serial PRIMARY KEY";
    else
      return null;

    return Arrays.asList(
        "CREATE TABLE sepaterminueberweisung (" + id +
        ", konto_id integer NOT NULL" +
        ", empfaenger_konto varchar(40) NOT NULL" +
        ", empfaenger_name varchar(140) NOT NULL" +
        ", empfaenger_bic varchar(15)" +
        ", betrag double precision NOT NULL" +
        ", zweck varchar(140)" +
        ", zweck2 varchar(140)" +
        ", zweck3 varchar(2000)" +
        ", termin date NOT NULL" +
        ", orderid varchar(100)" +
        ", endtoendid varchar(35)" +
        ", pmtinfid varchar(35)" +
        ", purposecode varchar(10)" +
        ", sepaid varchar(35)" +
        ", srcname varchar(140)" +
        ", srciban varchar(40)" +
        ", srcbic varchar(15)" +
        ", canchange integer" +
        ", candelete integer" +
        ", uncertain integer" +
        ", bank_record integer DEFAULT 0" +
        ", bank_orderid varchar(100)" +
        ", bank_iban varchar(40)" +
        ", bank_bic varchar(15)" +
        ", bank_name varchar(140)" +
        ", bank_betrag double precision" +
        ", bank_zweck varchar(140)" +
        ", bank_termin date" +
        ", bank_endtoendid varchar(35)" +
        ", bank_pmtinfid varchar(35)" +
        ", bank_purposecode varchar(10)" +
        ", FOREIGN KEY (konto_id) REFERENCES konto(id));",
        "CREATE INDEX idx_sepatermin_konto ON sepaterminueberweisung(konto_id);"
    );
  }
}
