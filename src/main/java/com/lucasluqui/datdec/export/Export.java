package com.lucasluqui.datdec.export;

import com.lucasluqui.datdec.util.FileUtil;
import com.lucasluqui.datdec.util.PathUtil;
import com.lucasluqui.datdec.util.ReflectionUtil;
import com.lucasluqui.datdec.util.StringUtil;
import com.threerings.export.BinaryImporter;
import com.threerings.export.XMLExporter;

import java.awt.*;
import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

public class Export
{
  public static void exportSingle (File file)
  {
    if (file.getName().contains("colordefs")) {
      ColorDefs.exportColorDefs(file, true);
      return;
    }

    convert(file);
  }

  public static int exportAll ()
  {
    List<String> fileNames = FileUtil.fileNamesInDirectory("rsrc/config/");
    int converted = 0;
    for (String fileName : fileNames) {
      // special delivery for parma.
      if (fileName.contains("colordefs")) continue;

      if (fileName.endsWith(".dat")) {
        convert(new File(PathUtil.getPathToConfig(fileName)));
        converted++;
      }
    }
    return converted;
  }

  public static int exportAllCrucible ()
  {
    List<String> fileNames = FileUtil.fileNamesInDirectory("crucible/rsrc/config/");
    int converted = 0;
    for (String fileName : fileNames) {
      if (fileName.endsWith(".dat")) {
        convert(new File(PathUtil.getPathToCrucibleConfig(fileName)));
        converted++;
      }
    }
    return converted;
  }

  private static void convert (File file)
  {
    String path = file.getAbsolutePath();
    String dest = path.replaceFirst("\\.dat$", ".xml");

    Method readObject = getReadObjectMethod();
    Method writeObject = getWriteObjectMethod();

    try (BinaryImporter in = new BinaryImporter(new FileInputStream(file))) {
      // read before opening the output, so that a failed read doesn't clobber an existing .xml.
      Object object = read(readObject, in, file);
      if (object == null) throw new RuntimeException("Nothing to export in " + file);

      try (XMLExporter out = new XMLExporter(new FileOutputStream(dest))) {
        while (object != null) {
          String className = StringUtil.sanitizedClassName(String.valueOf(object.getClass()));
          System.out.println("Exporting " + className + "...");
          try {
            writeObject.invoke(out, object);
          } catch (InvocationTargetException e) {
            throw new RuntimeException("Failed to write " + dest, e.getCause());
          } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
          }
          System.out.println("Successfully exported " + className);
          object = read(readObject, in, file);
        }
      }
    } catch (IOException e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * Reads the next object, or returns null once the end of the file is reached.
   */
  private static Object read (Method readObject, BinaryImporter in, File file)
  {
    try {
      return readObject.invoke(in);
    } catch (InvocationTargetException e) {
      if (e.getCause() instanceof EOFException) return null;
      throw new RuntimeException("Failed to read " + file, e.getCause());
    } catch (IllegalAccessException e) {
      throw new RuntimeException(e);
    }
  }

  protected static String floatArrayToString(float[] numbers) {
    StringBuilder sb = new StringBuilder();
    boolean first = true;
    for (float number : numbers) {
      if (first) {
        first = false;
      } else {
        sb.append(", ");
      }
      sb.append(number);
    }
    return sb.toString();
  }

  /**
   * Finds BinaryImporter::readObject by signature.
   */
  private static Method getReadObjectMethod ()
  {
    if (_readObject == null) {
      _readObject = ReflectionUtil.findMethod(BinaryImporter.class, Object.class);
    }
    return _readObject;
  }

  /**
   * Finds XMLExporter::writeObject by signature.
   */
  private static Method getWriteObjectMethod ()
  {
    if (_writeObject == null) {
      _writeObject = ReflectionUtil.findMethod(XMLExporter.class, void.class, Object.class);
    }
    return _writeObject;
  }

  private static Method _readObject;
  private static Method _writeObject;
}
