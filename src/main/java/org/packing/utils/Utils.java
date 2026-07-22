package org.packing.utils;

import java.util.List;
import org.packing.primitives.MArea;
import org.packing.primitives.MPointDouble;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.AffineTransformOp;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Scanner;

/**
 * Utility functions.
 *
 * @author Moises Baly
 */
public class Utils {

  private final static java.util.List<Color> colors =
      List.of(Color.DARK_GRAY, Color.BLUE, Color.GREEN, Color.YELLOW, Color.RED, Color.MAGENTA,
          Color.CYAN, Color.PINK, Color.ORANGE);
  private final static java.util.Random random = new java.util.Random();


  /**
   * Creates a Path2D geometric object from a set of points. Used for creating
   * MArea objects. Points for the path need to be given in counter clockwise
   * order.
   *
   * @param points set of points
   * @return Path2D object.
   */
  public static Path2D createShape(MPointDouble[] points) {
    Path2D path = new Path2D.Double();

    path.moveTo(points[0].getX(), points[0].getY());
    for (int i = 1; i < points.length; ++i) {
      path.lineTo(points[i].getX(), points[i].getY());
    }
    path.closePath();
    return path;
  }

  /**
   * Takes two rectangles and check if the first fits into the second
   *
   * @param o1 rectangle to be contained
   * @param o2 rectangle to be the container
   * @return true if o1 fits into o2, false otherwise
   * @see Rectangle2D
   */
  public static boolean fits(Rectangle2D o1, Rectangle2D o2) {
    return (o1.getHeight() <= o2.getHeight() && o1.getWidth() <= o2.getWidth());
  }

  /**
   * Takes two rectangles and check if the rotation of the first (90�) fits
   * into the other
   *
   * @param o1 rectangle to be rotated 90� and checked
   * @param o2 rectangle container
   * @return true if a 90� rotation of the first fits into the second, false
   * otherwise
   * @see Rectangle2D
   */
  public static boolean fitsRotated(Rectangle2D o1, Rectangle2D o2) {
    return (o1.getHeight() <= o2.getWidth() && o1.getWidth() <= o2.getHeight());
  }

  /**
   * Takes two rectangles and check if they have the same dimensions
   *
   * @param o1 first rectangle to check
   * @param o2 second rectangle to check
   * @return true if both rectangles have the same dimensions, false otherwise
   * @see Rectangle
   */
  public static boolean equalDimension(Rectangle o1, Rectangle o2) {
    return (o1.getWidth() == o2.getWidth() && o1.getHeight() == o2.getHeight());
  }

  /**
   * Grows a piece by the given margin on all its sides. Used to enforce a minimum separation
   * between pieces: if every piece is grown by half the desired gap, the packing algorithm can keep
   * placing pieces flush against each other and the real pieces will still end up a full gap apart.
   *
   * @param piece  piece to grow.
   * @param margin distance to add on every side. Values &lt;= 0 return a plain copy.
   * @return a new MArea, grown by margin, keeping the ID of the original.
   */
  public static MArea inflate(MArea piece, double margin) {
    if (margin <= 0) {
      return new MArea(piece, piece.getID());
    }
    if (piece.isRectangular()) {
      // Shortcut for the common case. Also the exact one: the boolean union below leaves a float
      // error of a few ulps, and the integer bounding box used by the packing rounds it outward,
      // which costs up to a couple of units of usable bin per piece.
      Rectangle2D.Double bb = piece.getBoundingBox2D();
      return new MArea(new Rectangle2D.Double(bb.getX() - margin, bb.getY() - margin,
          bb.getWidth() + 2 * margin, bb.getHeight() + 2 * margin), piece.getID());
    }
    // A stroke of width 2*margin is centered on the contour, so it sticks out exactly margin.
    // MITER joins keep the corners square, so a rectangle stays a rectangle.
    Stroke stroke =
        new BasicStroke((float) (2 * margin), BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER, 10f);
    Area grown = new Area(piece);
    grown.add(new Area(stroke.createStrokedShape(piece)));
    return new MArea(new Path2D.Double(grown), piece.getID());
  }

  /**
   * Draws a list of pieces taking into account the bin dimension and the
   * desired viewport dimension
   *
   * @param pieces            pieces to be drawn
   * @param viewPortDimension viewport Dimension
   * @param binDimension      bin real Dimension
   * @param name              name of the file to be drawn
   * @throws IOException if a problem occurs during the creation of the file
   * @see Dimension
   * @see IOException
   */
  public static void drawMAreasToFile(ArrayList<MArea> pieces, Dimension viewPortDimension,
      Dimension binDimension, String name) throws IOException {
    drawMAreasToFile(pieces, viewPortDimension, binDimension, name, 0);
  }

  /**
   * Same as {@link #drawMAreasToFile(ArrayList, Dimension, Dimension, String)}, but also marks the
   * border separation with a dashed line. The separation between pieces needs no marking: it is the
   * empty space left between them.
   *
   * @param borderSeparation free space kept between the bin border and any piece.
   */
  public static void drawMAreasToFile(ArrayList<MArea> pieces, Dimension viewPortDimension,
      Dimension binDimension, String name, double borderSeparation) throws IOException {
    BufferedImage img = new BufferedImage(viewPortDimension.width, viewPortDimension.height,
        BufferedImage.TYPE_INT_RGB);
    Graphics2D g2d = img.createGraphics();
    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2d.setColor(colors.get(random.nextInt(colors.size())));
    g2d.fillRect(0, 0, viewPortDimension.width + 20, (int) viewPortDimension.height + 20);
    g2d.setColor(Color.WHITE);
    g2d.fillRect(0, 0, viewPortDimension.width + 20, viewPortDimension.height + 20);
    //		g2d.fillRect(0, 0, viewPortDimension.width + 20, viewPortDimension.height + 20);
    g2d.setColor(Color.BLACK);
    for (int i = 0; i < pieces.size(); i++) {
      pieces.get(i).drawInViewPort(binDimension, viewPortDimension, g2d);
    }
    drwaBinBorder(g2d, binDimension, viewPortDimension);
    drawBorderSeparation(g2d, binDimension, viewPortDimension, borderSeparation);
    File outputfile = new File(name + ".png");
    img = flipAroundX(img);
    ImageIO.write(img, "png", outputfile);
  }

  private static void drwaBinBorder(Graphics2D g2d, Dimension binDimension,
      Dimension viewPortDimension) {
    double xFactor = viewPortDimension.getWidth() / binDimension.getWidth();
    double yFactor = viewPortDimension.getHeight() / binDimension.getHeight();
    AffineTransform transform = new AffineTransform();
    transform.scale(xFactor, yFactor);
    transform.translate(10, 10);
    Area a =
        new Area(new Rectangle2D.Double(0, 0, binDimension.getWidth(), binDimension.getHeight()));
    a.transform(transform);
    g2d.setColor(Color.BLUE);
    g2d.setStroke(new BasicStroke(2));
    g2d.draw(a);
  }

  /**
   * Draws the limit that the pieces must respect against the bin border, as a dashed rectangle.
   */
  private static void drawBorderSeparation(Graphics2D g2d, Dimension binDimension,
      Dimension viewPortDimension, double borderSeparation) {
    double width = binDimension.getWidth() - 2 * borderSeparation;
    double height = binDimension.getHeight() - 2 * borderSeparation;
    if (borderSeparation <= 0 || width <= 0 || height <= 0) {
      return;
    }
    double xFactor = viewPortDimension.getWidth() / binDimension.getWidth();
    double yFactor = viewPortDimension.getHeight() / binDimension.getHeight();
    AffineTransform transform = new AffineTransform();
    transform.scale(xFactor, yFactor);
    transform.translate(10, 10);
    Area a = new Area(new Rectangle2D.Double(borderSeparation, borderSeparation, width, height));
    a.transform(transform);
    g2d.setColor(Color.RED);
    g2d.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
        new float[] {12f, 8f}, 0f));
    g2d.draw(a);
  }

  /**
   * Flips the image horizontally
   *
   * @param image image to flip
   * @return Modified image
   */
  public static BufferedImage flipAroundX(BufferedImage image) {
    // Flip the image vertically
    AffineTransform tx = AffineTransform.getScaleInstance(1, -1);
    tx.translate(0, -image.getHeight(null));
    AffineTransformOp op = new AffineTransformOp(tx, AffineTransformOp.TYPE_NEAREST_NEIGHBOR);
    image = op.filter(image, null);
    return image;
  }

  public MArea preprocessing(MArea piece, Rectangle2D.Double container) throws Exception {
    Rectangle2D.Double bbox = piece.getBoundingBox2D();
    if (bbox.getWidth() > container.getWidth()) {
      piece.rotate(90);
      bbox = piece.getBoundingBox2D();
      if (bbox.getWidth() > container.getWidth() || bbox.getHeight() > container.getHeight()) {
        throw new Exception("The piece dimensions seem to be bigger than the container's");
      }
      return piece;
    }
    if (bbox.getHeight() > container.getHeight()) {
      piece.rotate(90);
      bbox = piece.getBoundingBox2D();
      if (bbox.getWidth() > container.getWidth() || bbox.getHeight() > container.getHeight()) {
        throw new Exception("The piece dimensions seem to be bigger than the container's");
      }
      return piece;
    }
    return piece;
  }

  /**
   * @param fileName File name to be read
   * @return @Object[] that contains the specified bin dimension, the
   * calculated viewport dimension and the pieces read from file:
   * position 0 - (Dimension)binDimension position 1 -
   * (Dimension)viewPortDimension position 2 - (MArea[])pieces
   * @throws IOException
   */
  public static Object[] loadPieces(String fileName) throws IOException {
    Scanner sc = new Scanner(new File(fileName));
    return readInput(sc);
  }

  /**
   * @param reader
   * @return @Object[] that contains the specified bin dimension, the
   * calculated viewport dimension and the pieces read from file:
   * position 0 - (Dimension)binDimension position 1 -
   * (Dimension)viewPortDimension position 2 - (MArea[])pieces
   * @throws IOException
   */
  public static Object[] loadPieces(BufferedReader reader) throws IOException {
    Scanner sc = new Scanner(reader);
    return readInput(sc);
  }

  /**
   * From a scanner, reads the pieces.
   *
   * @param scanner
   * @return
   */
  private static Object[] readInput(Scanner sc) {
    Dimension binDimension = new Dimension(sc.nextInt(), sc.nextInt());
    double x1 = binDimension.getWidth();
    double y1 = binDimension.getHeight();
    Dimension viewPortDimension;
    if (x1 > y1) {
      viewPortDimension = new Dimension(1500, (int) (1500 / (x1 / y1)));
    } else {
      viewPortDimension = new Dimension((int) (1500 / (y1 / x1)), 1500);
    }
    int N = sc.nextInt();
    sc.nextLine();
    MArea[] pieces = new MArea[N];
    int n = 0;
    while (n < N) {
      String s = sc.nextLine();
      String[] src = s.split("\\s+");
      if (src[0].equalsIgnoreCase("@")) {
        // hole piece
        if (n <= 0) {
          sc.close();
          return null;
        }
        MPointDouble[] points = new MPointDouble[src.length - 1];
        for (int j = 1; j < src.length; j++) {
          String[] point = src[j].split(",");
          double x = Double.valueOf(point[0]);
          double y = Double.valueOf(point[1]);
          points[j - 1] = new MPointDouble(x, y);
        }
        MArea outer = pieces[n - 1];
        MArea inner = new MArea(points, n);
        MArea area = new MArea(outer, inner);
        area.placeInPosition(0, 0);
        pieces[n - 1] = area;
        // TODO process repetitions in the holes processing section
      } else {
        ArrayList<MPointDouble> pointsArrayList = new ArrayList<MPointDouble>();
        HashSet<MPointDouble> set = new HashSet<MPointDouble>();
        for (int j = 0; j < src.length; j++) {
          String[] point = src[j].split(",");
          double x = Double.valueOf(point[0]);
          double y = Double.valueOf(point[1]);
          MPointDouble thisPoint = new MPointDouble(x, y);
          if (!set.contains(thisPoint)) {
            pointsArrayList.add(thisPoint);
            set.add(thisPoint);
          }
        }
        pieces[n] = new MArea(pointsArrayList.toArray(new MPointDouble[0]), n + 1);
        ++n;
      }
    }
    sc.close();
    Object[] result = { binDimension, viewPortDimension, pieces };
    return result;
  }

}
