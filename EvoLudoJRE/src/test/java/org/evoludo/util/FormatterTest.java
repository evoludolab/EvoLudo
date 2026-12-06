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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests for the GWT-safe number formatting in {@link Formatter}. Results are
 * checked against explicit expectations for edge cases and against an exact
 * {@link BigDecimal} reference for random numbers.
 */
class FormatterTest {

	/**
	 * The maximum number of decimal digits supported by {@link Formatter}.
	 */
	private static final int MAX_DIGITS = 12;

	/**
	 * The number of random values checked per test.
	 */
	private static final int SAMPLES = 50000;

	/**
	 * Check the plain decimal formats with and without trailing zeroes.
	 *
	 * @param x      the number to format
	 * @param digits the number of decimal places
	 * @param plain  the expected result without trailing zeroes
	 * @param fixed  the expected result with trailing zeroes
	 */
	@ParameterizedTest
	@CsvSource({
			"0.0, 2, 0, 0.00",
			"-0.0, 2, -0, -0.00",
			"-0.001, 2, -0, -0.00",
			"0.125, 2, 0.12, 0.12", // exact tie: half-even
			"0.375, 2, 0.38, 0.38", // exact tie: half-even
			"2.675, 2, 2.67, 2.67", // binary value below the tie
			"5.0E-4, 3, 0.001, 0.001", // binary value above the tie
			"2.5, 0, 2, 2",
			"3.5, 0, 4, 4",
			"9.999, 2, 10, 10.00",
			"-9.996, 2, -10, -10.00",
			"0.1, 12, 0.1, 0.100000000000",
			"1.0E-7, 3, 0, 0.000",
			"1.0E-7, 7, 0.0000001, 0.0000001",
			"12345678.9, 1, 12345678.9, 12345678.9",
			"1.0E23, 0, 100000000000000000000000, 100000000000000000000000",
			"-65608243898839.945, 2, -65608243898839.95, -65608243898839.95",
			"1108683230.1625195, 6, 1108683230.162519, 1108683230.162519" })
	void formatDecimal(double x, int digits, String plain, String fixed) {
		assertEquals(plain, Formatter.format(x, digits));
		assertEquals(fixed, Formatter.formatFix(x, digits));
	}

	/**
	 * Check the scientific format.
	 *
	 * @param x        the number to format
	 * @param digits   the maximum number of decimal places
	 * @param expected the expected result
	 */
	@ParameterizedTest
	@CsvSource({
			"0.0, 2, 0E0",
			"-0.0, 2, -0E0",
			"0.125, 2, 1.25E-1",
			"2.675, 2, 2.67E0",
			"2.5, 0, 2E0",
			"-23265.0, 3, -2.326E4", // exact tie: half-even (DecimalFormat rounds up)
			"9.999, 2, 1E1",
			"12345678.9, 2, 1.23E7",
			"1.0E-320, 2, 1E-320",
			"1.7976931348623157E308, 1, 1.8E308" })
	void formatScientific(double x, int digits, String expected) {
		assertEquals(expected, Formatter.formatSci(x, digits));
	}

	/**
	 * Check the percent formats with and without trailing zeroes.
	 *
	 * @param x      the number to format
	 * @param digits the number of decimal places
	 * @param plain  the expected result without trailing zeroes
	 * @param fixed  the expected result with trailing zeroes
	 */
	@ParameterizedTest
	@CsvSource({
			"0.0, 1, 0%, 0.0%",
			"-0.001, 1, -0.1%, -0.1%",
			"0.125, 0, 12%, 12%",
			"0.5, 2, 50%, 50.00%",
			"-72.1356, 12, -7213.559999999999%, -7213.559999999999%" })
	void formatPercent(double x, int digits, String plain, String fixed) {
		assertEquals(plain, Formatter.formatPercent(x, digits));
		assertEquals(fixed, Formatter.formatPercentFix(x, digits));
	}

	/**
	 * Check pretty formatting: plain decimals within the thresholds, HTML
	 * exponents outside, and no exponents of 0 or &pm;1 - e.g. for numbers that
	 * round to 1 from below.
	 *
	 * @param x        the number to format
	 * @param digits   the number of decimal places
	 * @param expected the expected HTML string
	 */
	@ParameterizedTest
	@CsvSource(delimiter = ';', value = {
			"0.9999999999999999; 2; 1",
			"-0.9999999999999999; 2; -1",
			"0.5; 2; 0.5",
			"12.5; 2; 12.5",
			"0.05; 2; 5⋅10<sup>-2</sup>",
			"1234.5; 2; 1.23⋅10<sup>3</sup>" })
	void pretty(double x, int digits, String expected) {
		assertEquals(expected, Formatter.pretty(x, digits));
	}

	/**
	 * Check non-finite numbers.
	 */
	@Test
	void formatNonFinite() {
		String inf = "∞";
		for (int d = 0; d <= MAX_DIGITS; d++) {
			assertEquals("NaN", Formatter.format(Double.NaN, d));
			assertEquals("NaN", Formatter.formatFix(Double.NaN, d));
			assertEquals("NaN", Formatter.formatSci(Double.NaN, d));
			assertEquals("NaN", Formatter.formatPercent(Double.NaN, d));
			assertEquals(inf, Formatter.format(Double.POSITIVE_INFINITY, d));
			assertEquals("-" + inf, Formatter.formatFix(Double.NEGATIVE_INFINITY, d));
			assertEquals("-" + inf, Formatter.formatSci(Double.NEGATIVE_INFINITY, d));
			assertEquals(inf + "%", Formatter.formatPercent(Double.POSITIVE_INFINITY, d));
		}
	}

	/**
	 * Compare plain, fixed and percent formats of random numbers to the exact
	 * reference.
	 */
	@Test
	void formatDecimalRandom() {
		Random rng = new Random(42);
		for (int n = 0; n < SAMPLES; n++) {
			double x = randomDouble(rng, n);
			double pct = x * 100.0;
			for (int d = 0; d <= MAX_DIGITS; d++) {
				String msg = "x=" + x + ", digits=" + d;
				assertEquals(refDecimal(x, d, false), Formatter.format(x, d), msg);
				assertEquals(refDecimal(x, d, true), Formatter.formatFix(x, d), msg);
				assertEquals(refDecimal(pct, d, false) + "%", Formatter.formatPercent(x, d), msg);
				assertEquals(refDecimal(pct, d, true) + "%", Formatter.formatPercentFix(x, d), msg);
			}
		}
	}

	/**
	 * Compare the scientific format of random numbers to the exact reference.
	 * Magnitudes are restricted to the range where ties are resolved exactly for
	 * all supported numbers of digits (see {@link Formatter}).
	 */
	@Test
	void formatScientificRandom() {
		Random rng = new Random(4711);
		for (int n = 0; n < SAMPLES; n++) {
			double x = randomDouble(rng, n);
			double abs = Math.abs(x);
			if (abs != 0.0 && (abs < 1e-9 || abs > 9e15))
				continue;
			for (int d = 0; d <= MAX_DIGITS; d++)
				assertEquals(refScientific(x, d), Formatter.formatSci(x, d), "x=" + x + ", digits=" + d);
		}
	}

	/**
	 * Draw a random number from one of several distributions, including numbers
	 * with few decimals and dyadic fractions, which produce (near) ties.
	 *
	 * @param rng the random number generator
	 * @param n   the sample index, which selects the distribution
	 * @return the random number
	 */
	private static double randomDouble(Random rng, int n) {
		double x;
		switch (n % 6) {
			case 0:
				x = rng.nextDouble() * Math.pow(10, rng.nextInt(40) - 20.0);
				break;
			case 1:
				x = Math.rint(rng.nextDouble() * 1e6) / Math.pow(10, rng.nextInt(8));
				break;
			case 2:
				x = rng.nextInt(100000) / Math.pow(2, rng.nextInt(20));
				break;
			case 3:
				x = Double.longBitsToDouble(rng.nextLong());
				if (Double.isNaN(x))
					x = 0.0;
				break;
			case 4:
				x = (rng.nextLong() >>> rng.nextInt(64)) * Math.pow(10, -rng.nextInt(18));
				break;
			default:
				x = (rng.nextInt(2000) - 1000) * 0.0005;
				break;
		}
		return rng.nextBoolean() ? -x : x;
	}

	/**
	 * Round the finite, non-negative {@code x} to {@code scale} decimal places as
	 * the reference. If the shortest representation of {@code x} has no more
	 * decimals, it is the result; otherwise the exact binary value is rounded
	 * half-even. This matches rounding the shortest representation and resolving
	 * ties with the exact value.
	 *
	 * @param x     the number to round
	 * @param scale the number of decimal places
	 * @return the rounded number
	 */
	private static BigDecimal refRound(double x, int scale) {
		BigDecimal shortest = new BigDecimal(Double.toString(x));
		if (shortest.stripTrailingZeros().scale() <= scale)
			return shortest.setScale(scale);
		return new BigDecimal(x).setScale(scale, RoundingMode.HALF_EVEN);
	}

	/**
	 * Reference for plain decimal formatting.
	 *
	 * @param x      the number to format
	 * @param digits the (maximum) number of decimal places
	 * @param fixed  {@code true} to include trailing zeroes
	 * @return the formatted number
	 */
	private static String refDecimal(double x, int digits, boolean fixed) {
		if (Double.isNaN(x))
			return "NaN";
		String sign = (x < 0.0 || 1.0 / x < 0.0) ? "-" : "";
		double abs = Math.abs(x);
		if (Double.isInfinite(abs))
			return sign + "∞";
		BigDecimal r = refRound(abs, digits);
		if (!fixed) {
			r = r.stripTrailingZeros();
			if (r.scale() < 0)
				r = r.setScale(0);
		}
		if (r.signum() == 0)
			r = BigDecimal.ZERO.setScale(fixed ? digits : 0);
		return sign + r.toPlainString();
	}

	/**
	 * Reference for scientific formatting.
	 *
	 * @param x      the number to format
	 * @param digits the maximum number of decimal places
	 * @return the formatted number
	 */
	private static String refScientific(double x, int digits) {
		String sign = (x < 0.0 || 1.0 / x < 0.0) ? "-" : "";
		double abs = Math.abs(x);
		if (abs == 0.0)
			return sign + "0E0";
		BigDecimal shortest = new BigDecimal(Double.toString(abs)).stripTrailingZeros();
		BigDecimal r = shortest.precision() <= digits + 1 ? shortest
				: new BigDecimal(abs).round(new MathContext(digits + 1, RoundingMode.HALF_EVEN));
		r = r.stripTrailingZeros();
		String unscaled = r.unscaledValue().toString();
		int exp = unscaled.length() - r.scale() - 1;
		StringBuilder sb = new StringBuilder(sign).append(unscaled.charAt(0));
		if (unscaled.length() > 1)
			sb.append('.').append(unscaled, 1, unscaled.length());
		return sb.append('E').append(exp).toString();
	}
}
