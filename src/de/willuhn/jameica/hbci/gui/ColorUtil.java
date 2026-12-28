/**********************************************************************
 *
 * Copyright (c) 2004 Olaf Willuhn
 * All rights reserved.
 * 
 * This software is copyrighted work licensed under the terms of the
 * Jameica License.  Please consult the file "LICENSE" for details. 
 *
 **********************************************************************/

package de.willuhn.jameica.hbci.gui;

import java.util.HashMap;
import java.util.Map;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.TreeItem;

import de.willuhn.jameica.gui.GUI;
import de.willuhn.jameica.hbci.Settings;
import de.willuhn.jameica.hbci.rmi.UmsatzTyp;
import de.willuhn.logging.Logger;

/**
 * Util-Klasse fuer Farb-Berechnungen.
 */
public class ColorUtil
{
  private final static Map<String,Color> colorCache = new HashMap<String,Color>();

  private static Boolean darkModeCache = null;
  private static long darkModeCacheTime = 0;

  /**
   * Erkennt den Dark Mode des Betriebssystems. Auf macOS via
   * AppleInterfaceStyle (SWT-Systemfarben bleiben nach einem
   * Theme-Wechsel zur Laufzeit stale), sonst per Helligkeit
   * der SWT-Systemfarbe. Kurz gecacht (250ms).
   */
  public static boolean isDarkMode()
  {
    long now = System.currentTimeMillis();
    if (darkModeCache != null && now - darkModeCacheTime < 250)
      return darkModeCache.booleanValue();
    boolean dark = false;
    if (System.getProperty("os.name", "").toLowerCase().contains("mac"))
    {
      try
      {
        Process proc = new ProcessBuilder("defaults", "read", "-g", "AppleInterfaceStyle").start();
        proc.getErrorStream().close();
        int rc = proc.waitFor();
        if (rc == 0)
        {
          String out = new String(proc.getInputStream().readAllBytes()).trim();
          dark = out.equalsIgnoreCase("Dark");
        }
      }
      catch (Exception e)
      {
        // Fallback unten
      }
    }
    if (!System.getProperty("os.name", "").toLowerCase().contains("mac") || darkModeCache == null)
    {
      // Auf Nicht-Mac-Systemen (oder bei Fehler) Helligkeit pruefen.
      // Auf macOS nur, wenn noch kein Cache-Wert existiert und der
      // defaults-Aufruf fehlschlug: dann gilt das Ergebnis oben nicht.
      try
      {
        RGB bg = GUI.getDisplay().getSystemColor(SWT.COLOR_WIDGET_BACKGROUND).getRGB();
        if (!System.getProperty("os.name", "").toLowerCase().contains("mac"))
          dark = (bg.red + bg.green + bg.blue) / 3 < 128;
      }
      catch (Exception e)
      {
        // dark bleibt false
      }
    }
    darkModeCache = Boolean.valueOf(dark);
    darkModeCacheTime = now;
    return dark;
  }

  private static Color themeColor(String key, RGB darkRgb, RGB lightRgb)
  {
    RGB rgb = isDarkMode() ? darkRgb : lightRgb;
    return colorCache.computeIfAbsent(key + ":" + rgb, s -> new Color(GUI.getDisplay(), rgb));
  }

  /** Hintergrundfarbe passend zum aktuellen System-Theme. */
  public static Color getThemeBackground()
  {
    return themeColor("theme.bg", new RGB(45, 45, 45), new RGB(255, 255, 255));
  }

  /** Vordergrundfarbe passend zum aktuellen System-Theme. */
  public static Color getThemeForeground()
  {
    return themeColor("theme.fg", new RGB(235, 235, 235), new RGB(0, 0, 0));
  }

  /** Rahmenfarbe passend zum aktuellen System-Theme. */
  public static Color getThemeBorder()
  {
    return themeColor("theme.border", new RGB(90, 90, 90), new RGB(180, 180, 180));
  }

  /**
   * Liefert die Farbe, in der der angegebene Wert gezeichnet werden soll.
   * @param value der Wert.
   * @return die Farbe.
   */
  public static Color getForeground(double value)
  {
    return adjustForDarkMode(ColorUtil.getColor(value,Settings.getBuchungSollForeground(),
                                    Settings.getBuchungHabenForeground(),
                                    de.willuhn.jameica.gui.util.Color.FOREGROUND.getSWTColor()));
  }

  /**
   * Hellt dunkle Vordergrundfarben (zB benutzerdefinierte Soll-/Haben-Farben)
   * im Dark Mode auf, damit sie auf dunklem Hintergrund lesbar bleiben.
   * @param color die Ausgangsfarbe.
   * @return die Farbe, ggf. aufgehellt.
   */
  public static Color adjustForDarkMode(Color color)
  {
    if (color == null || color.isDisposed())
      return color;
    if (!isDarkMode())
    {
      // Light Mode: zu helle Farben (zB Weiss) waeren auf weissem
      // Hintergrund unsichtbar -> abdunkeln.
      RGB rgb = color.getRGB();
      int brightness = (rgb.red + rgb.green + rgb.blue) / 3;
      if (brightness <= 180)
        return color;
      RGB darkened = new RGB(
          Math.max(0, rgb.red * 55 / 100),
          Math.max(0, rgb.green * 55 / 100),
          Math.max(0, rgb.blue * 55 / 100));
      return colorCache.computeIfAbsent(darkened.toString(), s -> new Color(GUI.getDisplay(), darkened));
    }
    RGB rgb = color.getRGB();
    int brightness = (rgb.red + rgb.green + rgb.blue) / 3;
    if (brightness >= 128)
      return color;
    RGB lightened = new RGB(
        Math.min(255, rgb.red + (255 - rgb.red) * 45 / 100),
        Math.min(255, rgb.green + (255 - rgb.green) * 45 / 100),
        Math.min(255, rgb.blue + (255 - rgb.blue) * 45 / 100));
    return colorCache.computeIfAbsent(lightened.toString(), s -> new Color(GUI.getDisplay(), lightened));
  }
  
  /**
   * Markiert die Zeile je nach Konfiguration entweder komplett farbig oder nur den Betrag in der angegebenen Spalte.
   * @param item die Zeile.
   * @param col die Spalte.
   * @param value der Wert.
   */
  public static void setForeground(TableItem item, int col, double value)
  {
    final boolean colorValue = Settings.getColorValues();
    
    if (colorValue)
      item.setForeground(col,getForeground(value));
    else
      item.setForeground(getForeground(value));
  }

  /**
   * Markiert die Zeile je nach Konfiguration entweder komplett farbig oder nur den Betrag in der angegebenen Spalte.
   * @param item die Zeile.
   * @param col die Spalte.
   * @param value der Wert.
   */
  public static void setForeground(TreeItem item, int col, double value)
  {
    final boolean colorValue = Settings.getColorValues();
    
    if (colorValue)
      item.setForeground(col,getForeground(value));
    else
      item.setForeground(getForeground(value));
  }
  
  /**
   * Markiert die angegebene Spalte in der Farbe der Umsatzkategorie.
   * @param item die Zeile.
   * @param col die Spalte.
   * @param ut die Umsatz-Kategorie.
   */
  public static void setForeground(TreeItem item, int col, UmsatzTyp ut)
  {
    final Color color = getColor(ut);
    if (color == null)
    {
      // Keine Eigenfarbe: explizit Theme-Foreground setzen, sonst
      // bleibt die (nach Theme-Wechsel stale) System-Schriftfarbe.
      if (col < 0)
        item.setForeground(getThemeForeground());
      else
        item.setForeground(col,getThemeForeground());
      return;
    }
    
    if (col < 0)
      item.setForeground(color);
    else
      item.setForeground(col,color);
  }
  
  /**
   * Markiert die angegebene Spalte in der Farbe der Umsatzkategorie.
   * @param item die Zeile.
   * @param col die Spalte.
   * @param ut die Umsatz-Kategorie.
   */
  public static void setForeground(TableItem item, int col, UmsatzTyp ut)
  {
    final Color color = getColor(ut);
    if (color == null)
    {
      // Keine Eigenfarbe: explizit Theme-Foreground setzen, sonst
      // bleibt die (nach Theme-Wechsel stale) System-Schriftfarbe.
      if (col < 0)
        item.setForeground(getThemeForeground());
      else
        item.setForeground(col,getThemeForeground());
      return;
    }
    
    if (col < 0)
      item.setForeground(color);
    else
      item.setForeground(col,color);
  }

  /**
   * Liefert die Farbe, in der der angegebene Wert gezeichnet werden soll.
   * @param value der Wert.
   * @param negative die Farbe fuer negative Werte.
   * @param positive die Farbe fuer positive Werte.
   * @param zero die Farbe fuer Null-Werte.
   * @return die Farbe.
   */
  public static <T> T getColor(double value, T negative, T positive, T zero)
  {
    if (value <= -0.01)
      return negative;
    
    if (value >= 0.01)
      return positive;
    
    return zero;
  }
  
  /**
   * Liefert die zu verwendende Farbe für die Umsatz-Kategorie.
   * @param ut die Kategorie.
   * @return die Farbe oder NULL, wenn keine Farbe verwendet werden soll.
   */
  public static Color getColor(UmsatzTyp ut)
  {
    try
    {
      if (ut == null || !ut.isCustomColor())
        return null;
      
      final int[] color = ut.getColor();
      if (color == null || color.length != 3)
        return null;
      
      final RGB rgb = new RGB(color[0],color[1],color[2]);
      return adjustForDarkMode(colorCache.computeIfAbsent(rgb.toString(), s -> new Color(GUI.getDisplay(),rgb)));
    }
    catch (Exception e)
    {
      Logger.error("unable to determine color",e);
      return null;
    }
  }

  
  /**
   * Hellt die Farbe auf.
   * @param color die Farbe.
   * @return die hellere Version davon.
   */
  public static int[] brighter(int[] color)
  {
    // Das Aufhellen intensiert die Farbe.
    final java.awt.Color c = new java.awt.Color(color[0],color[1],color[2]).brighter().brighter();
    
    final int r = c.getRed();
    final int g = c.getGreen();
    final int b = c.getBlue();

    // Wir desaturieren daher anschliessend noch etwas
    final float f = 0.61f;
    final float L = (0.3f * r) +
                    (0.6f * g) +
                    (0.1f * b);

    final int[] result = new int[]{
      (int) (r + f * (L - r)),
      (int) (g + f * (L - g)),
      (int) (b + f * (L - b)),
    };

    return result;
  }


}
