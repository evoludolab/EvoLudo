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

package org.evoludo.util;

/**
 * Collection of convenience methods for formatting numbers, vectors and
 * matrices as Strings.
 * <p>
 * Numbers are formatted without {@code java.text.DecimalFormat}, which is not
 * available in GWT, and without {@code long} or {@code BigDecimal}
 * arithmetic, which are slow in GWT. Instead, the shortest decimal
 * representation of a {@code double} (as returned by
 * {@link Double#toString(double)}) is rounded half-even on its digit string.
 * Ties are resolved with respect to the exact binary value, using error-free
 * {@code double} arithmetic. The output is locale independent ({@code '.'} as
 * decimal separator, no grouping) and otherwise identical to the corresponding
 * {@code DecimalFormat} patterns, except where {@code DecimalFormat} itself
 * rounds incorrectly. The only known deviation from exact rounding concerns
 * scientific formatting with 12 or more digits of numbers with magnitudes
 * below about <code>10<sup>-9</sup></code> or above
 * <code>2<sup>53</sup> &asymp; 9&middot;10<sup>15</sup></code>: if their
 * shortest representation ends in a tie, the tie is treated as genuine and
 * rounded to even, which may be off by one unit in the last digit.
 * 
 * @author Christoph Hauert
 */
public class Formatter {

	/**
	 * The maximum number of decimal digits to format.
	 */
	private static final int MAX_DIGITS = 12;

	/**
	 * Delimiter between matrix rows.
	 *
	 * <strong>Note:</strong> keep in sync with {@link CLOParser#MATRIX_DELIMITER}
	 */
	public static final String MATRIX_DELIMITER = "; ";

	/**
	 * Delimiter between vector elements.
	 *
	 * <strong>Note:</strong> keep in sync with {@link CLOParser#VECTOR_DELIMITER}
	 */
	public static final String VECTOR_DELIMITER = ", ";

	/**
	 * String representation of {@code NaN}, consistent with
	 * {@code java.text.DecimalFormat}.
	 */
	private static final String NAN = "NaN";

	/**
	 * String representation of infinity, consistent with
	 * {@code java.text.DecimalFormat}.
	 */
	private static final String INFINITY = "\u221E";

	/**
	 * Powers of ten that are exactly representable as {@code double}, i.e.
	 * <code>10<sup>0</sup></code> through <code>10<sup>22</sup></code>.
	 */
	private static final double[] POW10 = { 1e0, 1e1, 1e2, 1e3, 1e4, 1e5, 1e6, 1e7, 1e8, 1e9, 1e10, 1e11, 1e12,
			1e13, 1e14, 1e15, 1e16, 1e17, 1e18, 1e19, 1e20, 1e21, 1e22 };

	/**
	 * Veltkamp splitter <code>2<sup>27</sup>+1</code> for splitting a
	 * {@code double} into two halves with non-overlapping 26 bit mantissas.
	 */
	private static final double SPLITTER = 134217729.0;

	/**
	 * Ensure non-instantiability with private default constructor
	 */
	private Formatter() {
	}

	/**
	 * Format the vector <code>aVector</code> of type {@code T} as String with
	 * elements separated by '{@value #VECTOR_DELIMITER}'.
	 * 
	 * @param <T>     the type of the vector
	 * @param aVector the vector to format
	 * @return the formatted String vector
	 */
	public static <T> String format(T[] aVector) {
		return format(aVector, VECTOR_DELIMITER);
	}

	/**
	 * Format the vector <code>aVector</code> of type {@code T} as a String with
	 * elements separated by {@code delimiter} string.
	 * 
	 * @param <T>       the type of the vector
	 * @param aVector   the string vector to format
	 * @param delimiter the delimiter for separating the entries in {@code aVector}
	 * @return the formatted String vector
	 */
	public static <T> String format(T[] aVector, String delimiter) {
		if (aVector == null)
			return "";
		int len = aVector.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(aVector[0].toString());
		for (int i = 1; i < len; i++)
			sb.append(delimiter).append(aVector[i]);
		return sb.toString();
	}

	/**
	 * Format integer <code>anInteger</code> as String
	 * 
	 * @param anInteger number to format
	 * @return formatted <code>int</code> as String
	 */
	public static String format(int anInteger) {
		return Integer.toString(anInteger);
	}

	/**
	 * Format integer array/vector <code>aVector</code> as String. Elements are
	 * separated by '{@value #VECTOR_DELIMITER}'.
	 * 
	 * @param aVector array to format
	 * @return formatted <code>int[]</code> as String
	 */
	public static String format(int[] aVector) {
		if (aVector == null)
			return "";
		int len = aVector.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(format(aVector[0]));
		for (int i = 1; i < len; i++)
			sb.append(VECTOR_DELIMITER).append(format(aVector[i]));
		return sb.toString();
	}

	/**
	 * Format array/matrix of integers <code>aMatrix</code> as String. Column
	 * elements are separated by '{@value #VECTOR_DELIMITER}' and rows of elements
	 * by '{@value #MATRIX_DELIMITER}'.
	 * 
	 * @param aMatrix array to format
	 * @return formatted <code>int[][]</code> as String
	 */
	public static String format(int[][] aMatrix) {
		if (aMatrix == null)
			return "";
		int len = aMatrix.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(format(aMatrix[0]));
		for (int i = 1; i < len; i++)
			sb.append(MATRIX_DELIMITER).append(format(aMatrix[i]));
		return sb.toString();
	}

	/**
	 * Format double <code>aDouble</code> as String with at most <code>digits</code>
	 * decimal places (trailing zeroes are suppressed).
	 * 
	 * @param aDouble number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double</code> as String
	 */
	public static String format(double aDouble, int digits) {
		// at least zero, at most six decimal digits
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		return formatDecimal(aDouble, digits, false);
	}

	/**
	 * Format an arbitrary number of doubles as String formatted as an array of with
	 * at most <code>digits</code> decimal places (trailing zeroes are suppressed).
	 * 
	 * @param digits  the number of decimal places
	 * @param aDouble the variable number of doubles to format
	 * @return formatted <code>double</code> as String
	 * 
	 * @see #format(double[], int)
	 */
	public static String format(int digits, double... aDouble) {
		return format(aDouble, digits);
	}

	/**
	 * Format array/vector of doubles <code>aVector</code> as String. Elements are
	 * separated by '{@value #VECTOR_DELIMITER}' and formatted with at most
	 * <code>digits</code> decimal places (trailing zeroes are suppressed).
	 * 
	 * @param aVector array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[]</code> as String
	 */
	public static String format(double[] aVector, int digits) {
		if (aVector == null)
			return "";
		int len = aVector.length;
		if (len == 0)
			return "";
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		StringBuilder sb = new StringBuilder();
		sb.append(formatDecimal(aVector[0], digits, false));
		for (int i = 1; i < len; i++)
			sb.append(VECTOR_DELIMITER).append(formatDecimal(aVector[i], digits, false));
		return sb.toString();
	}

	/**
	 * Format array/matrix of doubles <code>aMatrix</code> as String. Column
	 * elements are separated by '{@value #VECTOR_DELIMITER}' and rows of elements
	 * by '{@value #MATRIX_DELIMITER}'. Each element is formatted with at most
	 * <code>digits</code> decimal places (trailing zeroes are suppressed).
	 * 
	 * @param aMatrix array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[][]</code> as String
	 */
	public static String format(double[][] aMatrix, int digits) {
		if (aMatrix == null)
			return "";
		int len = aMatrix.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(format(aMatrix[0], digits));
		for (int i = 1; i < len; i++)
			sb.append(MATRIX_DELIMITER).append(format(aMatrix[i], digits));
		return sb.toString();
	}

	/**
	 * Format array/vector of floats <code>aVector</code> as String. Elements are
	 * separated by '{@value #VECTOR_DELIMITER}' and formatted with at most
	 * <code>digits</code> decimal places (trailing zeroes are suppressed).
	 * 
	 * @param aVector array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>float[]</code> as String
	 */
	public static String format(float[] aVector, int digits) {
		if (aVector == null)
			return "";
		int len = aVector.length;
		if (len == 0)
			return "";
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		StringBuilder sb = new StringBuilder();
		sb.append(formatDecimal(aVector[0], digits, false));
		for (int i = 1; i < len; i++)
			sb.append(VECTOR_DELIMITER).append(formatDecimal(aVector[i], digits, false));
		return sb.toString();
	}

	/**
	 * Format array/matrix of floats <code>aMatrix</code> as String. Column elements
	 * are separated by '{@value #VECTOR_DELIMITER}' and rows of elements by
	 * '{@value #MATRIX_DELIMITER}'. Each element is formatted with at most
	 * <code>digits</code> decimal places (trailing zeroes are suppressed).
	 * 
	 * @param aMatrix array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>float[][]</code> as String
	 */
	public static String format(float[][] aMatrix, int digits) {
		if (aMatrix == null)
			return "";
		int len = aMatrix.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(format(aMatrix[0], digits));
		for (int i = 1; i < len; i++)
			sb.append(MATRIX_DELIMITER).append(format(aMatrix[i], digits));
		return sb.toString();
	}

	/**
	 * Format double <code>aDouble</code> as String with <code>digits</code> decimal
	 * places (trailing zeroes are included).
	 * 
	 * @param aDouble number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double</code> as String
	 */
	public static String formatFix(double aDouble, int digits) {
		// at least zero, at most six decimal digits
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		return formatDecimal(aDouble, digits, true);
	}

	/**
	 * Format array/vector of doubles <code>aVector</code> as String. Elements are
	 * separated by '{@value #VECTOR_DELIMITER}' and formatted with
	 * <code>digits</code> decimal places (trailing zeroes are included).
	 * 
	 * @param aVector array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[]</code> as String
	 */
	public static String formatFix(double[] aVector, int digits) {
		if (aVector == null)
			return "";
		int len = aVector.length;
		if (len == 0)
			return "";
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		StringBuilder sb = new StringBuilder();
		sb.append(formatDecimal(aVector[0], digits, true));
		for (int i = 1; i < len; i++)
			sb.append(VECTOR_DELIMITER).append(formatDecimal(aVector[i], digits, true));
		return sb.toString();
	}

	/**
	 * Format array/matrix of doubles <code>aMatrix</code> as String. Column
	 * elements are separated by '{@value #VECTOR_DELIMITER}' and rows of elements
	 * by '{@value #MATRIX_DELIMITER}'. Each element is formatted with
	 * <code>digits</code> decimal places (trailing zeroes are included).
	 * 
	 * @param aMatrix array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[][]</code> as String
	 */
	public static String formatFix(double[][] aMatrix, int digits) {
		if (aMatrix == null)
			return "";
		int len = aMatrix.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(formatFix(aMatrix[0], digits));
		for (int i = 1; i < len; i++)
			sb.append(MATRIX_DELIMITER).append(formatFix(aMatrix[i], digits));
		return sb.toString();
	}

	/**
	 * Format double <code>aDouble</code> as String with up to <code>digits</code>
	 * decimal places (trailing zeroes are suppressed) forcing scientific formatting
	 * including exponent (separated by 'E').
	 * 
	 * @param aDouble number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double</code> as String
	 */
	public static String formatSci(double aDouble, int digits) {
		// at least zero, at most six decimal digits
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		return formatScientific(aDouble, digits);
	}

	/**
	 * Format array/vector of doubles <code>aVector</code> as String. Elements are
	 * separated by '{@value #VECTOR_DELIMITER}' and formatted with up to
	 * <code>digits</code> decimal places (trailing zeroes are suppressed) forcing
	 * scientific formatting including exponent (separated by 'E').
	 * 
	 * @param aVector array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[]</code> as String
	 */
	public static String formatSci(double[] aVector, int digits) {
		if (aVector == null)
			return "";
		int len = aVector.length;
		if (len == 0)
			return "";
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		StringBuilder sb = new StringBuilder();
		sb.append(formatScientific(aVector[0], digits));
		for (int i = 1; i < len; i++)
			sb.append(VECTOR_DELIMITER).append(formatScientific(aVector[i], digits));
		return sb.toString();
	}

	/**
	 * Format array/matrix of doubles <code>aMatrix</code> as String. Column
	 * elements are separated by '{@value #VECTOR_DELIMITER}' and rows of elements
	 * by '{@value #MATRIX_DELIMITER}'. Each element is formatted with up to
	 * <code>digits</code> decimal places (trailing zeroes are suppressed) forcing
	 * scientific formatting including exponent (separated by 'E').
	 * 
	 * @param aMatrix array to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[][]</code> as String
	 */
	public static String formatSci(double[][] aMatrix, int digits) {
		if (aMatrix == null)
			return "";
		int len = aMatrix.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(formatSci(aMatrix[0], digits));
		for (int i = 1; i < len; i++)
			sb.append(MATRIX_DELIMITER).append(formatSci(aMatrix[i], digits));
		return sb.toString();
	}

	/**
	 * The thresholds for 'pretty' formatting of exponents for each number of
	 * digits. For absolute values between the upper and lower bound fixed
	 * formatting is used, otherwise scientific formatting is applied.
	 */
	private static final double[][] prettyThresholds = {
			/* 0 */ { 1.0, 1e3 },
			/* 1 */ { 1.0, 1e3 },
			/* 2 */ { 1.0, 1e3 },
			/* 3 */ { 1e-1, 1e3 },
			/* 4 */ { 1e-1, 1e4 },
			/* 5 */ { 1e-2, 1e5 },
			/* 6 */ { 1e-3, 1e6 },
			/* 7 */ { 1e-3, 1e6 },
			/* 8 */ { 1e-3, 1e6 },
			/* 9 */ { 1e-3, 1e6 },
			/* 10 */ { 1e-3, 1e6 },
			/* 11 */ { 1e-3, 1e6 },
			/* 12 */ { 1e-3, 1e6 } };

	/**
	 * Helper method to format a double <code>aDouble</code> as HTML string with
	 * <code>digits</code> decimal places (trailing zeroes are included).
	 * 
	 * @param aDouble the number to format
	 * @param digits  the number of decimal places
	 * @param pre     the prefix for the exponent
	 * @param post    the postfix for the exponent
	 * @return the formatted <code>double</code> as HTML string
	 */
	private static String prettyFormat(double aDouble, int digits, String pre, String post) {
		double[] thresh = prettyThresholds[digits];
		double abs = Math.abs(aDouble);
		// catch zero
		if (abs < Double.MIN_VALUE)
			return formatDecimal(aDouble, digits, false);
		if (abs > thresh[1] || abs < thresh[0]) {
			String sci = formatScientific(aDouble, digits);
			int expPos = sci.indexOf('E');
			if (expPos > -1 && expPos + 1 < sci.length()) {
				int exp = Integer.parseInt(sci.substring(expPos + 1));
				if (exp == 1 || exp == -1)
					return formatDecimal(aDouble, digits, false);
			}
			return sci.replace("E", pre) + post;
		}
		return formatDecimal(aDouble, digits, false);
	}

	/**
	 * Same as {@link #formatSci(double, int)} but formatting of exponent
	 * 'prettyfied' using HTML.
	 * 
	 * @param aDouble number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double</code> as HTML string
	 */
	public static String pretty(double aDouble, int digits) {
		return prettyFormat(aDouble, Math.max(Math.min(digits, MAX_DIGITS), 0), "⋅10<sup>", "</sup>");
	}

	/**
	 * Same as {@link #formatSci(double, int)} but formatting of exponent
	 * 'prettyfied' using HTML.
	 * 
	 * @param aDouble number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double</code> as HTML string
	 */
	public static String formatPretty(double aDouble, int digits) {
		return prettyFormat(aDouble, Math.max(Math.min(digits, MAX_DIGITS), 0), "⋅10^", "");
	}

	/**
	 * Same as {@link #formatSci(double[], int)} but formatting of exponents
	 * 'prettyfied' using HTML.
	 * 
	 * @param aVector number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[]</code> as HTML string
	 */
	public static String pretty(double[] aVector, int digits) {
		if (aVector == null)
			return "";
		int len = aVector.length;
		if (len == 0)
			return "";
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		StringBuilder sb = new StringBuilder();
		sb.append(pretty(aVector[0], digits));
		for (int i = 1; i < len; i++)
			sb.append(VECTOR_DELIMITER).append(pretty(aVector[i], digits));
		return sb.toString();
	}

	/**
	 * Same as {@link #formatSci(double[], int)} but formatting of exponents
	 * 'prettyfied' using HTML.
	 * 
	 * @param aMatrix number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double[][]</code> as HTML string
	 */
	public static String pretty(double[][] aMatrix, int digits) {
		if (aMatrix == null)
			return "";
		int len = aMatrix.length;
		if (len == 0)
			return "";
		StringBuilder sb = new StringBuilder();
		sb.append(pretty(aMatrix[0], digits));
		for (int i = 1; i < len; i++)
			sb.append(MATRIX_DELIMITER).append(pretty(aMatrix[i], digits));
		return sb.toString();
	}

	/**
	 * Format double <code>aDouble</code> as percent String with up to
	 * <code>digits</code> decimal places (trailing zeroes are omitted).
	 *
	 * @param aDouble number to format
	 * @param digits  maximum number of decimal places
	 * @return formatted <code>double</code> as String
	 *
	 * @see #formatPercentFix(double, int)
	 */
	public static String formatPercent(double aDouble, int digits) {
		// at least zero, at most MAX_DIGITS decimal digits
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		return formatPercent(aDouble, digits, false);
	}

	/**
	 * Format double <code>aDouble</code> as percent String with <code>digits</code>
	 * decimal places (trailing zeroes are included). Useful for values that are
	 * frequently updated, e.g. status lines, to prevent the width of the String
	 * from fluctuating.
	 *
	 * @param aDouble number to format
	 * @param digits  number of decimal places
	 * @return formatted <code>double</code> as String
	 *
	 * @see #formatPercent(double, int)
	 */
	public static String formatPercentFix(double aDouble, int digits) {
		// at least zero, at most MAX_DIGITS decimal digits
		digits = Math.max(Math.min(digits, MAX_DIGITS), 0);
		return formatPercent(aDouble, digits, true);
	}

	/**
	 * Format {@code aDouble} in plain decimal notation with (at most)
	 * {@code digits} decimal places. Equivalent to {@code java.text.DecimalFormat}
	 * with patterns {@code "0.##…"} (trailing zeroes suppressed) or
	 * {@code "0.00…"} (trailing zeroes included) but independent of the locale
	 * and safe for GWT (no {@code long} or {@code BigDecimal} arithmetic).
	 * Rounding is half-even with respect to the exact binary value of
	 * {@code aDouble}. Negative values that round to zero are formatted as
	 * {@code "-0"}, consistent with {@code DecimalFormat}.
	 *
	 * @param aDouble the number to format
	 * @param digits  the (maximum) number of decimal places, {@code >= 0}
	 * @param fixed   {@code true} to include trailing zeroes
	 * @return the formatted number
	 */
	private static String formatDecimal(double aDouble, int digits, boolean fixed) {
		if (Double.isNaN(aDouble))
			return NAN;
		StringBuilder sb = new StringBuilder();
		if (isNegative(aDouble))
			sb.append('-');
		double abs = Math.abs(aDouble);
		if (Double.isInfinite(abs))
			return sb.append(INFINITY).toString();
		Decimal dec = new Decimal(abs);
		dec.round(dec.point + digits);
		StringBuilder decDigits = dec.digits;
		int len = decDigits.length();
		int point = dec.point;
		if (len == 0 || point <= 0)
			sb.append('0');
		else {
			for (int i = 0; i < point; i++)
				sb.append(i < len ? decDigits.charAt(i) : '0');
		}
		int nFrac = 0;
		if (len > 0 && len > point) {
			sb.append('.');
			for (int i = point; i < len; i++, nFrac++)
				sb.append(i < 0 ? '0' : decDigits.charAt(i));
		}
		if (fixed && nFrac < digits) {
			if (nFrac == 0)
				sb.append('.');
			for (; nFrac < digits; nFrac++)
				sb.append('0');
		}
		return sb.toString();
	}

	/**
	 * Format {@code aDouble} in scientific notation with a single integer digit,
	 * at most {@code digits} decimal places (trailing zeroes suppressed) and the
	 * exponent separated by {@code 'E'}. Equivalent to
	 * {@code java.text.DecimalFormat} with patterns {@code "0.##…E0"} but
	 * independent of the locale and safe for GWT.
	 *
	 * @param aDouble the number to format
	 * @param digits  the maximum number of decimal places, {@code >= 0}
	 * @return the formatted number
	 *
	 * @see #formatDecimal(double, int, boolean)
	 */
	private static String formatScientific(double aDouble, int digits) {
		if (Double.isNaN(aDouble))
			return NAN;
		StringBuilder sb = new StringBuilder();
		if (isNegative(aDouble))
			sb.append('-');
		double abs = Math.abs(aDouble);
		if (Double.isInfinite(abs))
			return sb.append(INFINITY).toString();
		Decimal dec = new Decimal(abs);
		dec.round(digits + 1);
		StringBuilder decDigits = dec.digits;
		int len = decDigits.length();
		if (len == 0)
			return sb.append("0E0").toString();
		sb.append(decDigits.charAt(0));
		if (len > 1)
			sb.append('.').append(decDigits.substring(1));
		return sb.append('E').append(dec.point - 1).toString();
	}

	/**
	 * Format {@code aDouble} as a percentage with (at most) {@code digits} decimal
	 * places. Equivalent to {@code java.text.DecimalFormat} with patterns
	 * {@code "##0.##…%"} or {@code "##0.00…%"}.
	 *
	 * @param aDouble the number to format
	 * @param digits  the (maximum) number of decimal places, {@code >= 0}
	 * @param fixed   {@code true} to include trailing zeroes
	 * @return the formatted percentage
	 *
	 * @see #formatDecimal(double, int, boolean)
	 */
	private static String formatPercent(double aDouble, int digits, boolean fixed) {
		if (Double.isNaN(aDouble))
			return NAN;
		// same as DecimalFormat: scale in double precision before rounding
		return formatDecimal(aDouble * 100.0, digits, fixed) + "%";
	}

	/**
	 * Check whether {@code aDouble} is negative, including negative zero.
	 *
	 * @param aDouble the number to check
	 * @return {@code true} if {@code aDouble} is negative or {@code -0.0}
	 */
	private static boolean isNegative(double aDouble) {
		return aDouble < 0.0 || (aDouble == 0.0 && 1.0 / aDouble < 0.0);
	}

	/**
	 * Decimal representation of a finite, non-negative {@code double} as a string
	 * of significant digits <code>d<sub>1</sub>d<sub>2</sub>…</code> and the
	 * position of the decimal point, such that the value equals
	 * <code>0.d<sub>1</sub>d<sub>2</sub>&hellip; &times; 10<sup>point</sup></code>.
	 * The digits
	 * are initialized from {@link Double#toString(double)}, i.e. the shortest
	 * decimal that uniquely identifies the {@code double}, both on the JVM and in
	 * GWT (where it maps to JavaScript's number formatting). Leading and trailing
	 * zeroes are never stored; zero is represented by an empty digit string.
	 */
	private static final class Decimal {

		/**
		 * The {@code double} value represented by this decimal.
		 */
		private final double value;

		/**
		 * The significant digits (characters {@code '0'}–{@code '9'}) without leading
		 * or trailing zeroes.
		 */
		private final StringBuilder digits = new StringBuilder();

		/**
		 * The position of the decimal point relative to the first digit in
		 * {@link #digits}.
		 */
		private int point;

		/**
		 * Create the decimal representation of the finite, non-negative number
		 * {@code value}.
		 *
		 * @param value the number to represent
		 */
		Decimal(double value) {
			this.value = value;
			if (value == 0.0)
				return;
			// parse both Java ("1.0E-5") and JavaScript ("1e-5", "1e+21", "5") notations
			String str = Double.toString(value);
			int len = str.length();
			int intDigits = -1;
			int exp = 0;
			for (int i = 0; i < len; i++) {
				char c = str.charAt(i);
				if (c >= '0' && c <= '9') {
					digits.append(c);
					continue;
				}
				if (c == '.') {
					intDigits = digits.length();
					continue;
				}
				if (c == 'e' || c == 'E') {
					if (intDigits < 0)
						intDigits = digits.length();
					exp = parseExponent(str, i + 1);
					break;
				}
			}
			if (intDigits < 0)
				intDigits = digits.length();
			point = intDigits + exp;
			int lead = 0;
			while (lead < digits.length() && digits.charAt(lead) == '0')
				lead++;
			digits.delete(0, lead);
			point -= lead;
			stripTrailingZeros();
		}

		/**
		 * Parse the (optionally signed) decimal exponent in {@code str} starting at
		 * index {@code start}.
		 *
		 * @param str   the string to parse
		 * @param start the index of the first character of the exponent
		 * @return the exponent
		 */
		private static int parseExponent(String str, int start) {
			int len = str.length();
			boolean negative = false;
			if (start < len && (str.charAt(start) == '-' || str.charAt(start) == '+')) {
				negative = str.charAt(start) == '-';
				start++;
			}
			int exp = 0;
			for (int i = start; i < len; i++)
				exp = exp * 10 + (str.charAt(i) - '0');
			return negative ? -exp : exp;
		}

		/**
		 * Remove trailing zeroes from {@link #digits}.
		 */
		private void stripTrailingZeros() {
			int len = digits.length();
			while (len > 0 && digits.charAt(len - 1) == '0')
				len--;
			digits.setLength(len);
		}

		/**
		 * Round to the first {@code keep} significant digits using half-even
		 * rounding. If {@code keep} is negative or zero, the result may be zero (empty
		 * digits) or a single digit {@code 1} at the next higher decimal position.
		 *
		 * @param keep the number of significant digits to keep
		 */
		void round(int keep) {
			int len = digits.length();
			if (keep >= len)
				return;
			boolean up;
			if (keep < 0)
				up = false;
			else {
				char next = digits.charAt(keep);
				if (next != '5')
					up = next > '5';
				else if (len > keep + 1)
					up = true;
				else
					up = roundTieUp(keep);
			}
			digits.setLength(Math.max(keep, 0));
			if (up)
				increment();
			stripTrailingZeros();
		}

		/**
		 * Add one unit in the last place of {@link #digits}, propagating carries.
		 */
		private void increment() {
			for (int i = digits.length() - 1; i >= 0; i--) {
				char c = digits.charAt(i);
				if (c != '9') {
					digits.setCharAt(i, (char) (c + 1));
					return;
				}
				digits.setCharAt(i, '0');
			}
			// all nines (or no digits): 99.9 -> 100
			digits.setLength(0);
			digits.append('1');
			point++;
		}

		/**
		 * Decide the rounding direction when the digits end in a single {@code 5}
		 * right after the first {@code keep} digits, i.e. the shortest decimal
		 * representation {@code D} is exactly half-way between two candidates.
		 * Because {@code D} merely identifies the binary {@code value}, the exact
		 * {@code value} is compared to {@code D}: with {@code s} such that
		 * <code>D &times; 10<sup>s</sup></code> is an integer (of at most 17 digits),
		 * the sign of <code>(value - D) &times; 10<sup>s</sup></code> is determined
		 * exactly using only {@code double} arithmetic. The product is evaluated with
		 * Dekker's error-free transformation and the integer is split into two exactly
		 * representable parts, such that all differences are exact by the Sterbenz
		 * lemma. Genuine ties are rounded to even. For ties at integer
		 * positions of values beyond <code>2<sup>53</sup></code>, or if
		 * <code>10<sup>s</sup></code> is not exactly representable, the tie is
		 * assumed genuine.
		 * <p>
		 * References:
		 * <ul>
		 * <li>Dekker, T. J. (1971) A floating-point technique for extending the
		 * available precision. Numerische Mathematik 18:224&ndash;242.
		 * <a href="https://doi.org/10.1007/BF01397083">doi:
		 * 10.1007/BF01397083</a>
		 * <li>Sterbenz, P. H. (1974) Floating-Point Computation. Prentice-Hall,
		 * Englewood Cliffs, NJ. <a href=
		 * "https://openlibrary.org/isbn/9780133224955">ISBN
		 * 978-0-13-322495-5</a>
		 * </ul>
		 * 
		 * @param keep the number of significant digits to keep
		 * @return {@code true} to round up
		 */
		private boolean roundTieUp(int keep) {
			boolean even = keep == 0 || (digits.charAt(keep - 1) - '0') % 2 == 0;
			int len = digits.length();
			int s = len - point;
			// s <= 0: value is an integer; D is exact for values below 2^53
			if (s <= 0 || s >= POW10.length)
				return !even;
			// D * 10^s = hi + lo with lo the last four digits; hi = X * 10^4 with
			// X < 10^13 is exact because X * 625 < 2^53
			int split = Math.max(len - 4, 0);
			double hi = 0.0;
			for (int i = 0; i < split; i++)
				hi = hi * 10.0 + (digits.charAt(i) - '0');
			hi *= POW10[len - split];
			double lo = 0.0;
			for (int i = split; i < len; i++)
				lo = lo * 10.0 + (digits.charAt(i) - '0');
			double scale = POW10[s];
			double prod = value * scale;
			// both differences are exact (Sterbenz lemma); prod + err == value * scale
			double diff = (prod - hi) - lo;
			// the sign of a rounded sum equals the sign of the exact sum
			diff += productError(value, scale, prod);
			if (diff != 0.0)
				return diff > 0.0;
			return !even;
		}

		/**
		 * Dekker's error-free product: return {@code err} such that
		 * {@code a * b == prod + err} holds exactly, where {@code prod} is the
		 * rounded floating point product of {@code a} and {@code b}. The factors
		 * are split into high and low halves with Veltkamp's method, as described by
		 * Dekker (1971). The result is exact unless the product overflows or
		 * underflows.
		 * <p>
		 * Reference:
		 * <ul>
		 * <li>Dekker, T. J. (1971) A floating-point technique for extending the
		 * available precision. Numerische Mathematik 18:224&ndash;242.
		 * <a href="https://doi.org/10.1007/BF01397083">doi:
		 * 10.1007/BF01397083</a>
		 * </ul>
		 *
		 * @param a    the first factor
		 * @param b    the second factor
		 * @param prod the rounded product {@code a * b}
		 * @return the rounding error of the product
		 */
		private static double productError(double a, double b, double prod) {
			double c = SPLITTER * a;
			double aHi = c - (c - a);
			double aLo = a - aHi;
			c = SPLITTER * b;
			double bHi = c - (c - b);
			double bLo = b - bHi;
			return ((aHi * bHi - prod) + aHi * bLo + aLo * bHi) + aLo * bLo;
		}
	}
}
