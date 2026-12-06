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

import org.evoludo.util.Color;

/**
 * The platform for mapping data onto AWT colors for 2D visualizations in JRE.
 * The color maps themselves are platform agnostic:
 * <dl>
 * <dt>{@link ColorMap.Index}</dt>
 * <dd>Associates integer indices with colors.</dd>
 * <dt>{@link ColorMap.Gradient1D}</dt>
 * <dd>One dimensional color gradient spanning two or more colors.</dd>
 * <dt>{@link ColorMap.Hue}</dt>
 * <dd>Special case of <code>Gradient1D</code> where the gradient follows the
 * color hue.</dd>
 * <dt>{@link ColorMap.Gradient2D}</dt>
 * <dd>Two dimensional gradient with each dimension represented by one
 * color.</dd>
 * <dt>{@link ColorMap.GradientND}</dt>
 * <dd>Multi-dimensional gradient spanned by an identical number of colors</dd>
 * </dl>
 * For example, {@code new ColorMap.Index<>(ColorMapJRE.PLATFORM, colors)}
 * creates an index color map for AWT colors.
 * <p>
 * Colors are specified as {@link Color}, shared with GWT, and translated into
 * {@link java.awt.Color} for drawing.
 * 
 * @author Christoph Hauert
 */
public final class ColorMapJRE {

	/**
	 * The platform for AWT colors.
	 */
	public static final ColorMap.Platform<java.awt.Color> PLATFORM = new ColorMap.Platform<java.awt.Color>() {

		@Override
		public java.awt.Color convert(int argb) {
			return new java.awt.Color(argb, true);
		}

		@Override
		public java.awt.Color[] newArray(int size) {
			return new java.awt.Color[size];
		}

		@Override
		public java.awt.Color[][] newArray(int rows, int cols) {
			return new java.awt.Color[rows][cols];
		}
	};

	/**
	 * Private constructor: utility class with static members only.
	 */
	private ColorMapJRE() {
	}

	/**
	 * Convert {@code color} into a {@link java.awt.Color} for drawing in the JRE.
	 * 
	 * @param color the color to convert
	 * @return the corresponding AWT color, or {@code null} if {@code color} is
	 *         {@code null}
	 */
	public static java.awt.Color toAWT(Color color) {
		if (color == null)
			return null;
		return new java.awt.Color(color.getRGB(), true);
	}

	/**
	 * Convert {@code colors} into an array of {@link java.awt.Color}s for drawing
	 * in the JRE.
	 * 
	 * @param colors the colors to convert
	 * @return the corresponding AWT colors, or {@code null} if {@code colors} is
	 *         {@code null}
	 */
	public static java.awt.Color[] toAWT(Color[] colors) {
		if (colors == null)
			return null;
		java.awt.Color[] awt = new java.awt.Color[colors.length];
		for (int n = 0; n < colors.length; n++)
			awt[n] = toAWT(colors[n]);
		return awt;
	}
}
