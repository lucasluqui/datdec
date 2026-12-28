package com.lucasluqui.datdec.export;

import com.lucasluqui.datdec.DatdecSettings;
import com.lucasluqui.datdec.util.FileUtil;
import com.lucasluqui.datdec.util.PathUtil;
import com.lucasluqui.datdec.util.ReflectionUtil;
import com.lucasluqui.datdec.util.StringUtil;
import com.threerings.export.BinaryExporter;
import com.threerings.export.XMLImporter;

import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

public class Import
{
  public static void importSingle (File file)
  {
    if (file.getName().contains("colordefs")) {
      ColorDefs.importColorDefs(file);
      return;
    }

    convert(file);
  }

  public static int importAll ()
  {
    List<String> fileNames = FileUtil.fileNamesInDirectory("rsrc/config/");
    int converted = 0;
    for (String fileName : fileNames) {
      // different format, has to be imported on its own.
      if (fileName.contains("colordefs")) continue;

      if (fileName.endsWith(".xml")) {
        convert(new File(PathUtil.getPathToConfig(fileName)));
        converted++;
      }
    }
    return converted;
  }

  private static void convert (File file)
  {
    String path = file.getAbsolutePath();
    String dest = path.replaceFirst("\\.xml$", ".dat");

    Method readObject = getReadObjectMethod();
    Method writeObject = getWriteObjectMethod();

    // convert in memory first, so that a failed import doesn't clobber the existing .dat.
    ByteArrayOutputStream converted = new ByteArrayOutputStream();

    try (XMLImporter in = new XMLImporter(new FileInputStream(file))) {
      Object object = read(readObject, in, file);
      if (object == null) throw new RuntimeException("Nothing to import in " + file);

      try (BinaryExporter out = new BinaryExporter(converted)) {
        while (object != null) {
          String className = StringUtil.sanitizedClassName(String.valueOf(object.getClass()));
          System.out.println("Importing " + className + "...");
          try {
            writeObject.invoke(out, object);
          } catch (InvocationTargetException e) {
            throw new RuntimeException("Failed to convert " + file, e.getCause());
          } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
          }
          System.out.println("Successfully imported " + className + "...");
          object = read(readObject, in, file);
        }
      }

      if (DatdecSettings.doBackups) FileUtil.backupFile(dest);
      Files.write(Paths.get(dest), converted.toByteArray());
    } catch (IOException e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * Reads the next object, or returns null once the end of the file is reached.
   */
  private static Object read (Method readObject, XMLImporter in, File file)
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

  /**
   * Finds XMLImporter::readObject by signature.
   */
  private static Method getReadObjectMethod ()
  {
    if (_readObject == null) {
      _readObject = ReflectionUtil.findMethod(XMLImporter.class, Object.class);
    }
    return _readObject;
  }

  /**
   * Finds BinaryExporter::writeObject by signature.
   */
  private static Method getWriteObjectMethod ()
  {
    if (_writeObject == null) {
      _writeObject = ReflectionUtil.findMethod(BinaryExporter.class, void.class, Object.class);
    }
    return _writeObject;
  }

  private static Method _readObject;
  private static Method _writeObject;
}
