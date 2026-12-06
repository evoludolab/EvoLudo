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
		assertEquals(Color.BLACK.blend(Color.WHITE, 0.5).getRGB(), map.translate(0.5).getRGB());
		assertEquals(ColorMap.FAILED_COLOR.getRGB(), map.translate(Double.NaN).getRGB());
		assertEquals(ColorMap.FAILED_COLOR.getRGB(), map.translate(2.0).getRGB());
		assertEquals(0.5, map.valueOf(map.translate(0.5)), 1e-12);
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
	}

	/**
	 * An N-dimensional gradient blends the trait colors by the data values and
	 * converts to a 1D gradient through its trait colors.
	 */
	@Test
	void gradientND() {
		Color[] colors = { Color.RED, Color.GREEN, Color.BLUE };
		ColorMap.GradientND<java.awt.Color> map = new ColorMap.GradientND<>(AWT, colors, 2);
		double[] data = { 0.25, 0.5, 0.25 };
		// blended colors are quantized to 64 levels per component
		int argb = Color.blend(new Color[] { Color.RED, Color.GREEN }, new double[] { 0.25, 0.5 }).getRGB() & 0xfcfcfcfc;
		argb |= (argb >>> 6) & 0x03030303;
		assertEquals(argb, map.translate(data).getRGB());
		// full intensity and opacity are preserved
		assertEquals(Color.GREEN.getRGB(), map.translate(new double[] { 0.0, 1.0 }).getRGB());
		assertEquals(ColorMap.FAILED_COLOR.getRGB(), map.translate(new double[] { Double.NaN, 0.0 }).getRGB());
		// cached: same object for the same color
		assertSame(map.translate(data), map.translate(new double[] { 0.25, 0.5, 0.25 }));
		ColorMap.Gradient1D<java.awt.Color> map1D = map.toGradient1D(5);
		assertEquals(Color.RED.getRGB(), map1D.translate(0.0).getRGB());
		assertEquals(Color.GREEN.getRGB(), map1D.translate(1.0).getRGB());
	}
}
