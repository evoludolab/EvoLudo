//
// EvoLudo Project
//
// Copyright 2010-2026 Christoph Hauert
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//	http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// For publications in any form, you are kindly requested to attribute the
// author and project as follows:
//
//	Hauert, Christoph (<year>) EvoLudo Project, https://www.evoludo.org
//			(doi: 10.5281/zenodo.14591549 [, <version>])
//
//	<year>:    year of release (or download), and
//	<version>: optional version number (as reported in output header
//			or GUI console) to simplify replication of reported results.
//
// The formatting may be adjusted to comply with publisher requirements.
//

package org.evoludo.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.evoludo.util.Color;
import org.junit.jupiter.api.Test;

/**
 * Tests for the platform agnostic color maps in {@link ColorMap}, using the
 * {@link ColorMapJRE#PLATFORM JRE platform}.
 */
class ColorMapTest {

	/**
	 * The platform used for the tests.
	 */
	private static final ColorMap.Platform<java.awt.Color> AWT = ColorMapJRE.PLATFORM;

	/**
	 * Index colors keep the transparency of translucent colors and apply
	 * {@code alpha} to opaque ones.
	 */
	@Test
	void index() {
		Color[] colors = { Color.RED, Color.BLUE.withAlpha(Color.FAINT) };
		ColorMap.Index<java.awt.Color> map = new ColorMap.Index<>(AWT, colors, Color.TRANSLUCENT);
		java.awt.Color[] result = map.getColors();
		assertEquals(2, result.length);
		assertEquals(Color.RED.withAlpha(Color.TRANSLUCENT).getRGB(), result[0].getRGB());
		assertEquals(Color.BLUE.withAlpha(Color.FAINT).getRGB(), result[1].getRGB());
		java.awt.Color[] out = new java.awt.Color[3];
		map.translate(new int[] { 1, 0, 1 }, out);
		assertSame(result[1], out[0]);
		assertSame(result[0], out[1]);
	}

	/**
	 * A 1D gradient spans the colors from start to end and flags invalid values.
	 */
	@Test
	void gradient1D() {
		ColorMap.Gradient1D<java.awt.Color> map = new ColorMap.Gradient1D<>(AWT, Color.BLACK, Color.WHITE, 11);
		assertEquals(Color.BLACK.getRGB(), map.translate(0.0).getRGB());
		assertEquals(Color.WHITE.getRGB(), map.translate(1.0).getRGB());
		assertEquals(new Color(128, 128, 128).getRGB(), map.translate(0.5).getRGB());
		assertEquals(ColorMap.FAILED_COLOR.getRGB(), map.translate(Double.NaN).getRGB());
		assertEquals(ColorMap.FAILED_COLOR.getRGB(), map.translate(2.0).getRGB());
		assertEquals(0.5, map.valueOf(map.translate(0.5)), 1e-12);
	}

	/**
	 * A 1D gradient from a transparent color fades in rather than darkens.
	 */
	@Test
	void gradient1DTransparent() {
		ColorMap.Gradient1D<java.awt.Color> map = new ColorMap.Gradient1D<>(AWT, Color.TRANSPARENT, Color.RED, 11);
		assertEquals(Color.TRANSPARENT.getRGB(), map.translate(0.0).getRGB());
		assertEquals(Color.RED.getRGB(), map.translate(1.0).getRGB());
		assertEquals(Color.RED.withAlpha(128).getRGB(), map.translate(0.5).getRGB());
	}

	/**
	 * Hues are opaque and run from red through green to blue.
	 */
	@Test
	void hue() {
		ColorMap.Hue<java.awt.Color> map = new ColorMap.Hue<>(AWT, 0.0, 2.0 / 3.0, 3);
		assertEquals(Color.RED.getRGB(), map.translate(0.0).getRGB());
		assertEquals(Color.GREEN.getRGB(), map.translate(0.5).getRGB());
		assertEquals(Color.BLUE.getRGB(), map.translate(1.0).getRGB());
	}

	/**
	 * A 2D gradient without dependent trait has black in the corner where both
	 * traits are zero.
	 */
	@Test
	void gradient2D() {
		ColorMap.Gradient2D<java.awt.Color> map = new ColorMap.Gradient2D<>(AWT,
				new Color[] { Color.RED, Color.GREEN }, 11);
		assertEquals(Color.BLACK.getRGB(), map.translate(new double[] { 0.0, 0.0 }).getRGB());
		assertEquals(Color.RED.getRGB(), map.translate(new double[] { 1.0, 0.0 }).getRGB());
		assertEquals(Color.YELLOW.getRGB(), map.translate(new double[] { 1.0, 1.0 }).getRGB());
	}

	/**
	 * A 2D gradient with a dependent trait mixes the trait colors weighted by
	 * their densities, with the dependent trait's color filling the remainder.
	 */
	@Test
	void gradient2DDependent() {
		ColorMap.Gradient2D<java.awt.Color> map = new ColorMap.Gradient2D<>(AWT,
				new Color[] { Color.RED, Color.GREEN, Color.BLUE }, 2, 11);
		assertEquals(Color.BLUE.getRGB(), map.translate(new double[] { 0.0, 0.0, 1.0 }).getRGB());
		assertEquals(Color.GREEN.getRGB(), map.translate(new double[] { 0.0, 1.0, 0.0 }).getRGB());
		assertEquals(new Color(128, 0, 128).getRGB(), map.translate(new double[] { 0.5, 0.0, 0.5 }).getRGB());
		assertEquals(new Color(128, 128, 0).getRGB(), map.translate(new double[] { 0.5, 0.5, 0.0 }).getRGB());
		// a transparent dependent (e.g. vacant space) fades the trait colors out
		map = new ColorMap.Gradient2D<>(AWT, new Color[] { Color.RED, Color.GREEN, Color.TRANSPARENT }, 2, 11);
		assertEquals(Color.RED.withAlpha(128).getRGB(), map.translate(new double[] { 0.5, 0.0, 0.5 }).getRGB());
		assertEquals(new Color(128, 128, 0).getRGB(), map.translate(new double[] { 0.5, 0.5, 0.0 }).getRGB());
	}

	/**
	 * Scaling the independent traits of a 2D gradient with a dependent trait by a
	 * common factor keeps the data on the simplex, and rounding at the edge of the
	 * simplex never yields the failed color.
	 */
	@Test
	void gradient2DSimplexRange() {
		Color[] colors = { Color.RED, Color.GREEN, Color.BLUE };
		ColorMap.Gradient2D<java.awt.Color> map = new ColorMap.Gradient2D<>(AWT, colors, 2, 11);
		map.setSimplexRange(0.2);
		assertEquals(Color.RED.getRGB(), map.translate(new double[] { 0.2, 0.0, 0.8 }).getRGB());
		assertEquals(new Color(128, 128, 0).getRGB(), map.translate(new double[] { 0.1, 0.1, 0.8 }).getRGB());
		assertEquals(Color.BLUE.getRGB(), map.translate(new double[] { 0.0, 0.0, 1.0 }).getRGB());
		// odd nGradient = 99: bins 1.5 and 97.5 round (to even) to 2 and 98
		map = new ColorMap.Gradient2D<>(AWT, colors, 0, 100);
		java.awt.Color edge = map.translate(new double[] { 0.0, 1.5 / 99, 97.5 / 99 });
		assertNotEquals(ColorMap.FAILED_COLOR.getRGB(), edge.getRGB());
		assertEquals(255, edge.getAlpha());
	}

	/**
	 * Scaling the independent traits of an N-dimensional gradient with a
	 * dependent trait by a common factor enhances sparse traits.
	 */
	@Test
	void gradientNDSimplexRange() {
		ColorMap.GradientND<java.awt.Color> map = new ColorMap.GradientND<>(AWT,
				new Color[] { Color.RED, Color.GREEN, Color.BLUE }, 2);
		map.setSimplexRange(0.5);
		assertEquals(quantized(128, 128, 0), map.translate(new double[] { 0.25, 0.25, 0.5 }).getRGB());
		assertEquals(Color.GREEN.getRGB(), map.translate(new double[] { 0.0, 0.5, 0.5 }).getRGB());
		// rounding errors of the scaled weights are tolerated
		assertEquals(Color.RED.getRGB(), map.translate(new double[] { 0.5 + 1e-12, 0.0, 0.5 }).getRGB());
	}

	/**
	 * Gradients that do not show one trait (e.g. vacant space) add the colors of
	 * the other traits onto a background color, which fills the remainder. Each
	 * trait spans its full range, such that all can be at their maximum, and
	 * occupied sites are opaque even on a translucent background.
	 */
	@Test
	void gradientBackground() {
		Color faint = Color.GRAY.withAlpha(100);
		Color[] colors = { Color.RED, Color.GREEN, faint };
		ColorMap.Gradient2D<java.awt.Color> map2D = new ColorMap.Gradient2D<>(AWT, colors, 2, faint, 11);
		assertFalse(map2D.isSimplex());
		assertEquals(faint.getRGB(), map2D.translate(new double[] { 0.0, 0.0, 1.0 }).getRGB());
		assertEquals(Color.YELLOW.getRGB(), map2D.translate(new double[] { 1.0, 1.0, 0.0 }).getRGB());
		assertEquals(Color.RED.getRGB(), map2D.translate(new double[] { 1.0, 0.0, 0.0 }).getRGB());
		// per-trait ranges: half the maximum density of each trait
		map2D.setRange(new double[] { 0.0, 0.0, 0.0 }, new double[] { 0.5, 0.5, 1.0 });
		assertEquals(Color.YELLOW.getRGB(), map2D.translate(new double[] { 0.5, 0.5, 0.0 }).getRGB());
		ColorMap.GradientND<java.awt.Color> mapND = new ColorMap.GradientND<>(AWT, colors, 2, faint);
		assertFalse(mapND.isSimplex());
		assertEquals(Color.YELLOW.getRGB(), mapND.translate(new double[] { 1.0, 1.0, 0.0 }).getRGB());
		// empty site: the faint background (quantized like all blended colors)
		java.awt.Color empty = mapND.translate(new double[] { 0.0, 0.0, 1.0 });
		assertEquals(quantized(128, 128, 128) & 0x00ffffff, empty.getRGB() & 0x00ffffff);
		assertEquals(100 | (100 >>> 6), empty.getAlpha());
		mapND.setRange(new double[] { 0.0, 0.0, 0.0 }, new double[] { 0.5, 0.25, 1.0 });
		assertEquals(Color.YELLOW.getRGB(), mapND.translate(new double[] { 0.5, 0.25, 0.0 }).getRGB());
	}

	/**
	 * Expected color of {@link ColorMap.GradientND} for the given components,
	 * quantized to 64 levels per component with the top level restored to full
	 * intensity.
	 * 
	 * @param red   the red component
	 * @param green the green component
	 * @param blue  the blue component
	 * @return the quantized ARGB value
	 */
	private static int quantized(int red, int green, int blue) {
		int argb = new Color(red, green, blue).getRGB() & 0xfcfcfcfc;
		return argb | ((argb >>> 6) & 0x03030303);
	}

	/**
	 * An N-dimensional gradient with a dependent trait mixes the trait colors
	 * weighted by their densities, with the dependent trait's color filling the
	 * remainder, and converts to a 1D gradient through its trait colors.
	 */
	@Test
	void gradientND() {
		Color[] colors = { Color.RED, Color.GREEN, Color.BLUE };
		ColorMap.GradientND<java.awt.Color> map = new ColorMap.GradientND<>(AWT, colors, 2);
		double[] data = { 0.25, 0.5, 0.25 };
		assertEquals(quantized(64, 128, 64), map.translate(data).getRGB());
		// full intensity and opacity are preserved
		assertEquals(Color.GREEN.getRGB(), map.translate(new double[] { 0.0, 1.0, 0.0 }).getRGB());
		assertEquals(Color.BLUE.getRGB(), map.translate(new double[] { 0.0, 0.0, 1.0 }).getRGB());
		assertEquals(ColorMap.FAILED_COLOR.getRGB(), map.translate(new double[] { Double.NaN, 0.0, 0.0 }).getRGB());
		// outside of the simplex
		assertEquals(ColorMap.FAILED_COLOR.getRGB(), map.translate(new double[] { 0.75, 0.75, 0.0 }).getRGB());
		// cached: same object for the same color
		assertSame(map.translate(data), map.translate(new double[] { 0.25, 0.5, 0.25 }));
		ColorMap.Gradient1D<java.awt.Color> map1D = map.toGradient1D(5);
		assertEquals(Color.RED.getRGB(), map1D.translate(0.0).getRGB());
		assertEquals(Color.GREEN.getRGB(), map1D.translate(1.0).getRGB());
	}

	/**
	 * The dependent trait of an N-dimensional gradient need not be the last one.
	 */
	@Test
	void gradientNDDependentFirst() {
		ColorMap.GradientND<java.awt.Color> map = new ColorMap.GradientND<>(AWT,
				new Color[] { Color.RED, Color.GREEN, Color.BLUE }, 0);
		assertEquals(quantized(128, 64, 64), map.translate(new double[] { 0.5, 0.25, 0.25 }).getRGB());
		assertEquals(Color.RED.getRGB(), map.translate(new double[] { 1.0, 0.0, 0.0 }).getRGB());
		assertEquals(Color.BLUE.getRGB(), map.translate(new double[] { 0.0, 0.0, 1.0 }).getRGB());
	}

	/**
	 * Without a dependent trait an N-dimensional gradient adds the trait colors
	 * onto black, weighted by the data values, like {@link ColorMap.Gradient2D}.
	 */
	@Test
	void gradientNDAdditive() {
		ColorMap.GradientND<java.awt.Color> map = new ColorMap.GradientND<>(AWT,
				new Color[] { Color.RED, Color.GREEN, Color.BLUE });
		assertEquals(Color.BLACK.getRGB(), map.translate(new double[] { 0.0, 0.0, 0.0 }).getRGB());
		assertEquals(Color.YELLOW.getRGB(), map.translate(new double[] { 1.0, 1.0, 0.0 }).getRGB());
		assertEquals(Color.WHITE.getRGB(), map.translate(new double[] { 1.0, 1.0, 1.0 }).getRGB());
		assertEquals(quantized(128, 64, 0), map.translate(new double[] { 0.5, 0.25, 0.0 }).getRGB());
		// translucent colors on a translucent background stay translucent (alpha
		// is quantized like the color components)
		ColorMap.GradientND<java.awt.Color> translucent = new ColorMap.GradientND<>(AWT,
				Color.withAlpha(new Color[] { Color.RED, Color.GREEN, Color.BLUE }, 192),
				Color.BLACK.withAlpha(192));
		assertEquals(192 | (192 >>> 6), translucent.translate(new double[] { 0.5, 0.25, 0.0 }).getAlpha());
	}
}
