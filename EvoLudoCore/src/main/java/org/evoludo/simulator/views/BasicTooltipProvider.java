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

package org.evoludo.simulator.views;

/**
 * Graphs that provide basic tooltips should implement this interface. The
 * tooltip string may include HTML formatting.
 * 
 * <h2>Important</h2>
 * The implementation must be agnostic of GWT or JRE implementations and cannot
 * take advantage of view specific features.
 * 
 * @see org.evoludo.graphics.TooltipProvider
 * 
 * @author Christoph Hauert
 */
public interface BasicTooltipProvider {

	/**
	 * Table style for tooltips.
	 */
	static final String TABLE_STYLE = "<table style='border-collapse:collapse;border-spacing:0;'>";

	/**
	 * Table row end for tooltips.
	 */
	static final String TABLE_ROW_END = "</td></tr>";

	/**
	 * Table end for tooltips.
	 */
	static final String TABLE_END = "</table>";

	/**
	 * Table row separator for tooltips.
	 */
	static final String TABLE_SEPARATOR = "<tr><td colspan='2'><hr/></td></tr>";

	/**
	 * Table row start for tooltips.
	 */
	static final String TABLE_ROW_START = "<tr><td><i>";

	/**
	 * Table row start for tooltips, right aligned.
	 */
	static final String TABLE_ROW_START_RIGHT = "<tr><td style='text-align:right'><i>";

	/**
	 * Table row start for tooltips, right aligned with color.
	 */
	static final String TABLE_ROW_START_COLOR = "<tr><td style='text-align:right'><i style='color:";

	/**
	 * Table cell separator for tooltips.
	 */
	static final String TABLE_CELL_NEXT = ":</i></td><td>";

	/**
	 * Inline color swatch for tooltips. Use a background color instead of a
	 * colored text glyph so reader engines that override text color keep the marker.
	 */
	static final String SPAN_COLOR = "<span style='display:inline-block;width:0.8em;height:0.8em;"
			+ "background-color:";

	/**
	 * Table cell separator for tooltips with color.
	 */
	static final String TABLE_CELL_NEXT_COLOR = TABLE_CELL_NEXT + SPAN_COLOR;

	/**
	 * Table cell swatch suffix used to highlight categorical values in tooltips.
	 */
	static final String TABLE_CELL_BULLET = ";border:1px solid rgba(0,0,0,0.25);"
			+ "box-sizing:border-box;vertical-align:-0.08em;margin-right:0.25em;'></span> ";

	/**
	 * Start of bold text in tooltips.
	 */
	static final String BOLD_START = "<b>";

	/**
	 * End of bold text in tooltips.
	 */
	static final String BOLD_END = "</b>";

	/**
	 * Line break in tooltips.
	 */
	static final String LINE_BREAK = "<br/>";

	/**
	 * Get a table row of a tooltip with {@code label} and {@code value}.
	 *
	 * @param label the label of the row
	 * @param value the value of the row
	 * @return the table row
	 */
	static String tableRow(String label, Object value) {
		return TABLE_ROW_START + label + TABLE_CELL_NEXT + value + TABLE_ROW_END;
	}

	/**
	 * Get a table row of a tooltip with the right-aligned {@code label} and
	 * {@code value}.
	 *
	 * @param label the label of the row
	 * @param value the value of the row
	 * @return the table row
	 */
	static String tableRowRight(String label, Object value) {
		return TABLE_ROW_START_RIGHT + label + TABLE_CELL_NEXT + value + TABLE_ROW_END;
	}

	/**
	 * Get a table row of a tooltip with the right-aligned {@code label} in the CSS
	 * color {@code color} and {@code value}.
	 *
	 * @param color the CSS color of the label
	 * @param label the label of the row
	 * @param value the value of the row
	 * @return the table row
	 */
	static String tableRowColor(String color, String label, Object value) {
		return TABLE_ROW_START_COLOR + color + ";'>" + label + TABLE_CELL_NEXT + value + TABLE_ROW_END;
	}

	/**
	 * Get the tooltip at the scaled coordinates {@code (x,y)} with the origin in
	 * the lower left corner of the graph.
	 * 
	 * @param x the {@code x} coordinate
	 * @param y the {@code y} coordinate
	 * @return the tooltip
	 */
	public default String getTooltipAt(double x, double y) {
		return null;
	}

	/**
	 * Get the tooltip for the location with index {@code index}. The index
	 * typically refers to an individual node but may equally refer to a location on
	 * a lattice for PDE models or trait distributions.
	 * 
	 * @param index the {@code index} of the location
	 * @return the tooltip
	 */
	public default String getTooltipAt(int index) {
		return null;
	}
}
