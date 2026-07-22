package org.packing.core;


import org.packing.primitives.MArea;
import org.packing.utils.Utils;

import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class BinPacking {
	/**
	 * Entry point for the application. Applies the packing strategies to the
	 * provided pieces, with no separation between pieces nor against the bin border.
	 *
	 * @param pieces            pieces to be nested inside the bins.
	 * @param binDimension      dimensions for the generated bins.
	 * @param viewPortDimension dimensions of the view port for the bin images generation
	 * @return list of generated bins.
	 */
	public static Bin[] BinPackingStrategy(MArea[] pieces, Dimension binDimension, Dimension viewPortDimension) {
		return BinPackingStrategy(pieces, binDimension, viewPortDimension, 0, 0);
	}

	/**
	 * Entry point for the application. Applies the packing strategies to the
	 * provided pieces, keeping the requested separations.
	 * <p>
	 * Both separations are expressed in the same units as the bin dimensions, and they do not stack:
	 * a piece sitting against the border keeps exactly <code>borderSeparation</code> of free space,
	 * not <code>borderSeparation + packageSeparation</code>.
	 *
	 * @param pieces             pieces to be nested inside the bins.
	 * @param binDimension       dimensions for the generated bins.
	 * @param viewPortDimension  dimensions of the view port for the bin images generation
	 * @param packageSeparation  minimum free space between any two pieces, on all their sides.
	 * @param borderSeparation   minimum free space between the bin border and any piece. Values below
	 *                           half the package separation are raised to it.
	 * @return list of generated bins, holding the pieces at their real (not grown) size.
	 */
	public static Bin[] BinPackingStrategy(MArea[] pieces, Dimension binDimension, Dimension viewPortDimension,
										   double packageSeparation, double borderSeparation) {
		System.out.println(".............Started computation of bin placements.............");
		/*
		 * The separations are enforced geometrically instead of by changing the placement rules:
		 * every piece is grown by half a package separation, so two pieces placed flush end up a
		 * full package separation apart. The bin is then shrunk by whatever border separation is
		 * left after that half package separation, so both separations never add up.
		 */
		double margin = Math.max(packageSeparation, 0) / 2;
		int offset = (int) Math.round(Math.max(borderSeparation - margin, 0));
		Dimension packingDimension = new Dimension(binDimension.width - 2 * offset, binDimension.height - 2 * offset);
		if (packingDimension.width <= 0 || packingDimension.height <= 0) {
			throw new IllegalArgumentException("A border separation of " + borderSeparation
					+ " leaves no usable space in a " + binDimension.width + "x" + binDimension.height + " bin");
		}

		Map<Integer, MArea> originals = new HashMap<Integer, MArea>();
		MArea[] grown = new MArea[pieces.length];
		for (int i = 0; i < pieces.length; i++) {
			originals.put(pieces[i].getID(), new MArea(pieces[i], pieces[i].getID()));
			grown[i] = Utils.inflate(pieces[i], margin);
		}

		ArrayList<Bin> bins = new ArrayList<Bin>();
		int nbin = 0;
		boolean stillToPlace = true;
		MArea[] notPlaced = grown;
		double t1 = System.currentTimeMillis();
		while (stillToPlace) {
			stillToPlace = false;
			Bin bin = new Bin(packingDimension);
			notPlaced = bin.BBCompleteStrategy(notPlaced);

			bin.compress();

			notPlaced = bin.dropPieces(notPlaced);

			if (bin.getNPlaced() == 0) {
				// An empty bin means the next one would be empty too: bail out instead of looping forever.
				throw new IllegalArgumentException("Piece " + notPlaced[0].getID() + " does not fit in a "
						+ packingDimension.width + "x" + packingDimension.height + " bin once the separations are applied");
			}
			bin.shrinkToRealPieces(originals, margin, offset, binDimension);

			System.out.println("Bin " + (++nbin) + " generated");
			bins.add(bin);
			if (notPlaced.length > 0)
				stillToPlace = true;
		}
		double t2 = System.currentTimeMillis();
		System.out.println();
		System.out.println("Number of used bins: " + nbin);
		System.out.println("Computation time:" + ((t2 - t1) / 1000) / 60 + " minutes");
		System.out.println();
		return bins.toArray(new Bin[0]);
	}

}
