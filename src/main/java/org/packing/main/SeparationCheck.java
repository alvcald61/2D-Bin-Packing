package org.packing.main;

import org.packing.core.Bin;
import org.packing.core.BinPacking;
import org.packing.primitives.MArea;
import org.packing.utils.Utils;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * Self check for the package/border separation support. Packs a known set of pieces and verifies
 * that the resulting gaps are the requested ones. Run it with:
 * <p>
 * <code>mvn exec:java -Dexec.mainClass="org.packing.main.SeparationCheck"</code>
 */
public class SeparationCheck {

	private static final double PACKAGE_SEPARATION = 40;
	private static final double BORDER_SEPARATION = 60;
	/** placeInPosition rounds to integer coordinates, so gaps can be off by a unit. */
	private static final double TOLERANCE = 2;

	/** Non square bin and non square pieces, so a mistake on a single axis cannot pass unnoticed. */
	private static final int[][] SIZES =
			{ {500, 200}, {500, 200}, {200, 300}, {200, 300}, {300, 150} };

	public static void main(String[] args) throws IOException {
		Dimension binDimension = new Dimension(1200, 800);
		MArea[] pieces = new MArea[SIZES.length];
		for (int i = 0; i < pieces.length; i++) {
			pieces[i] = new MArea(new Rectangle(0, 0, SIZES[i][0], SIZES[i][1]), i + 1);
		}

		Bin[] bins = BinPacking.BinPackingStrategy(pieces, binDimension, binDimension,
				PACKAGE_SEPARATION, BORDER_SEPARATION);

		check(bins.length == 1, "expected a single bin, got " + bins.length);
		MArea[] placed = bins[0].getPlacedPieces();
		check(placed.length == pieces.length, "expected " + pieces.length + " placed pieces, got " + placed.length);
		check(bins[0].getDimension().equals(binDimension), "the bin should report its real dimensions");

		for (MArea piece : placed) {
			Rectangle2D.Double bb = piece.getBoundingBox2D();
			int[] size = SIZES[piece.getID() - 1];
			// The piece may have been rotated, so compare the sides regardless of the axis.
			double shortSide = Math.min(bb.getWidth(), bb.getHeight());
			double longSide = Math.max(bb.getWidth(), bb.getHeight());
			check(Math.abs(shortSide - Math.min(size[0], size[1])) <= TOLERANCE
							&& Math.abs(longSide - Math.max(size[0], size[1])) <= TOLERANCE,
					"piece " + piece.getID() + " was not restored to its real size: " + bb);
			checkGap(bb.getX(), "left border");
			checkGap(bb.getY(), "bottom border");
			checkGap(binDimension.getWidth() - bb.getMaxX(), "right border");
			checkGap(binDimension.getHeight() - bb.getMaxY(), "top border");
		}

		for (int i = 0; i < placed.length; i++) {
			for (int j = i + 1; j < placed.length; j++) {
				Rectangle2D.Double a = placed[i].getBoundingBox2D();
				Rectangle2D.Double b = placed[j].getBoundingBox2D();
				// Two boxes are separated by the largest of their gaps on each axis.
				double gapX = Math.max(a.getX() - b.getMaxX(), b.getX() - a.getMaxX());
				double gapY = Math.max(a.getY() - b.getMaxY(), b.getY() - a.getMaxY());
				double gap = Math.max(gapX, gapY);
				check(gap >= PACKAGE_SEPARATION - TOLERANCE, "pieces " + placed[i].getID() + " and "
						+ placed[j].getID() + " are only " + gap + " apart, expected " + PACKAGE_SEPARATION
						+ " (" + a + " vs " + b + ")");
			}
		}

		checkAllFourBorders(binDimension);

		Utils.drawMAreasToFile(new ArrayList<MArea>(Arrays.asList(placed)), binDimension, binDimension,
				"SeparationCheck", BORDER_SEPARATION);
		System.out.println("OK - separations respected. See SeparationCheck.png");
	}

	/**
	 * The packing pushes the pieces towards one corner, so a bin that is not full never proves
	 * anything about the two remaining borders. A single piece spanning the whole usable area has to
	 * touch the four border limits at once, and fit.
	 */
	private static void checkAllFourBorders(Dimension binDimension) {
		int width = (int) (binDimension.getWidth() - 2 * BORDER_SEPARATION);
		int height = (int) (binDimension.getHeight() - 2 * BORDER_SEPARATION);
		MArea[] pieces = { new MArea(new Rectangle(0, 0, width, height), 1) };

		Bin[] bins = BinPacking.BinPackingStrategy(pieces, binDimension, binDimension,
				PACKAGE_SEPARATION, BORDER_SEPARATION);

		check(bins.length == 1, "a piece spanning the usable area should fit in a single bin");
		Rectangle2D.Double bb = bins[0].getPlacedPieces()[0].getBoundingBox2D();
		checkGap(bb.getX(), "left border");
		checkGap(bb.getY(), "bottom border");
		checkGap(binDimension.getWidth() - bb.getMaxX(), "right border");
		checkGap(binDimension.getHeight() - bb.getMaxY(), "top border");
	}

	private static void checkGap(double gap, String what) {
		check(gap >= BORDER_SEPARATION - TOLERANCE,
				"only " + gap + " of free space against the " + what + ", expected " + BORDER_SEPARATION);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}
}
