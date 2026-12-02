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

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.evoludo.math.Combinatorics;

/**
 * Utility class to read and write plist-files with some customizations to store
 * the bit-patterns for doubles to allow for perfect reproducibility.
 * 
 * @see #encodeKey(String, double)
 * @see PlistParser#parse(String)
 * 
 * @author Christoph Hauert
 */
public class Plist extends HashMap<String, Object> {

	/**
	 * Explicit serialization UID. Without this, the JVM derives a default UID
	 * from the class's structural fingerprint (fields, constructors, non-private
	 * methods), which {@link org.evoludo.simulator.exec.TestEvoLudo#hashSHA256
	 * TestEvoLudo#hashSHA256} embeds in every SHA-256 test hash via
	 * {@code ObjectOutputStream}. That silently invalidates every stored
	 * reference SHA whenever this class merely gains or loses a method.
	 * Pinning the UID decouples the two.
	 */
	private static final long serialVersionUID = 1L;

	/**
	 * The flag to indicate if the comparison should fail fast, i.e. after first
	 * issue encountered.
	 * <p>
	 * <strong>Note:</strong> {@code transient} - this and the other bookkeeping
	 * fields below track the state of a {@link #diff(Plist, Collection)} call
	 * against some other, unrelated plist; they are not part of this plist's own
	 * data and must be excluded from (Java object) serialization. Otherwise a
	 * content hash computed from the serialized plist depends on whatever
	 * comparison happened to be run on it previously, rather than purely on its
	 * own content.
	 */
	transient boolean failFast = false;

	/**
	 * The number of repeated messages to report before skipping further messages.
	 */
	static final int N_REPEAT = 3;

	/**
	 * String constant for opening an {@code array} during plist generation.
	 */
	static final String ARRAY_OPEN = "<array>\n";

	/**
	 * String constant for closing an {@code array} during plist generation.
	 */
	static final String ARRAY_CLOSE = "</array>\n";

	/**
	 * String constant for opening an {@code integer} entry during plist generation.
	 */
	static final String INTEGER_OPEN = "<integer>";

	/**
	 * String constant for closing an {@code integer} entry during plist generation.
	 */
	static final String INTEGER_CLOSE = "</integer>\n";

	/**
	 * String constant for opening an {@code integer} entry during plist generation.
	 */
	static final String KEY_OPEN = "<key>";

	/**
	 * String constant for closing an {@code key} entry during plist generation.
	 */
	static final String KEY_CLOSE = "</key>\n";

	/**
	 * String constant for opening an {@code real} entry during plist generation.
	 */
	static final String REAL_OPEN = "<real>";

	/**
	 * String constant for closing an {@code real} entry during plist generation.
	 */
	static final String REAL_CLOSE = "L</real>\n";

	/**
	 * String constant for opening an {@code string} entry during plist generation.
	 */
	static final String STRING_OPEN = "<string>";

	/**
	 * String constant for closing an {@code string} entry during plist generation.
	 */
	static final String STRING_CLOSE = "</string>\n";

	/**
	 * String constant for reporting differences in keys.
	 */
	static final String DIFF_KEY = "key '";

	/**
	 * The logger for this class.
	 */
	private static final Logger LOGGER = Logger.getLogger(Plist.class.getName());

	/**
	 * Construct a new plist.
	 */
	public Plist() {
		nRepeat = N_REPEAT;
		repeat = 0;
	}

	/**
	 * Set verbose mode to report all differences.
	 */
	public void verbose() {
		nRepeat = Integer.MAX_VALUE;
	}

	/**
	 * Set quiet mode to suppress all differences.
	 */
	public void quiet() {
		nRepeat = 0;
	}

	/**
	 * Check if in fail-fast mode.
	 * 
	 * @return <code>true</code> if fail-fast mode is set
	 */
	public boolean failfast() {
		return failFast;
	}

	/**
	 * Set the fail-fast mode to stop comparisons after the first issue encountered.
	 * 
	 * @param failfast the fail-fast-flag
	 */
	public void failfast(boolean failfast) {
		failFast = failfast;
		nRepeat = failFast ? 0 : N_REPEAT;
	}

	/**
	 * Get the number of issues found.
	 * 
	 * @return the number of issues
	 */
	public int getNIssues() {
		return nIssues;
	}

	/**
	 * Get the number of major issues found.
	 * 
	 * @return the number of issues
	 */
	public int getNMajor() {
		return nIssues - nNumerical;
	}

	/**
	 * Get the number of minor issues found (most likely numerical).
	 * 
	 * @return the number of issues
	 */
	public int getNMinor() {
		return nNumerical;
	}

	/**
	 * Compare this plist to {@code plist}.
	 * 
	 * @param plist the plist to compare against
	 * @return the number of differences
	 */
	public int diff(Plist plist) {
		return diff(plist, new ArrayList<>());
	}

	/**
	 * Compare this plist to {@code plist} but ignore keys in {@code clo}.
	 *
	 * @param plist the reference {@code Plist} to compare against
	 * @param skip  the collection of keys to skip
	 * @return the number of differences
	 */
	public int diff(Plist plist, Collection<String> skip) {
		return diff(plist, skip, PRECISION_DIGITS);
	}

	/**
	 * Compare this plist to {@code plist} but ignore keys in {@code skip}, using
	 * {@code digits} significant digits to distinguish minor numerical issues
	 * from major differences. Useful for model types whose numerics are
	 * inherently noisier across platforms, e.g. SDE models accumulate
	 * platform-dependent ULP differences from {@code Math.log} in their Gaussian
	 * random number generator over many integration steps.
	 *
	 * <p>
	 * Keys in this plist that are missing in the reference {@code plist} are
	 * reported for information only and are not differences. This keeps older
	 * references valid after entries were added to exported states. Keys missing
	 * in this plist, on the other hand, are differences.
	 *
	 * @param plist  the reference {@code Plist} to compare against
	 * @param skip   the collection of keys to skip
	 * @param digits the number of significant digits
	 * @return the number of differences
	 *
	 * @see #PRECISION_DIGITS
	 */
	public int diff(Plist plist, Collection<String> skip, int digits) {
		nNumerical = 0;
		nIssues = 0;
		diffDict(plist, this, skip, digits);
		if (nNumerical > 0)
			reportDiff(nNumerical + " out of " + nIssues + " differences likely numerical rounding issues.");
		return nIssues;
	}

	/**
	 * Override hashCode to only use the actual plist content (HashMap entries).
	 * This ensures hash stability regardless of internal state fields.
	 */
	@Override
	public int hashCode() {
		return super.hashCode();
	}

	/**
	 * Override equals for consistency with hashCode.
	 */
	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (!(obj instanceof Plist))
			return false;
		return super.equals(obj);
	}

	/**
	 * Helper method to compare two plist-dictionaries.
	 *
	 * @param reference the reference {@code Plist}
	 * @param plist     the {@code Plist} to check
	 * @param skip      the collection of keys to skip
	 * @param digits    the number of significant digits, see
	 *                  {@link #checkRounding(Double, Double, int)}
	 */
	private void diffDict(Plist reference, Plist plist, Collection<String> skip, int digits) {
		// step 1: check if dict reference contains all keys of plist
		for (String key : plist.keySet()) {
			if (skip.contains(key) || reference.containsKey(key))
				continue;
			// new keys are not differences, e.g. entries added to exported states
			// after the reference was generated; report for information only
			if (LOGGER.isLoggable(Level.INFO))
				LOGGER.info(DIFF_KEY + key + "' missing in reference (new key).");
		}
		// step 2: check if dict plist contains all keys of reference
		for (Map.Entry<String, Object> entry : reference.entrySet()) {
			String key = entry.getKey();
			if (skip.contains(key))
				continue;
			if (!plist.containsKey(key)) {
				if (reference == this)
					continue;
				processDiff(DIFF_KEY + key + "' missing in plist.");
				if (failFast)
					return;
				continue;
			}
			// step 3: compare entries this
			Object val = entry.getValue();
			Object pval = plist.get(key);
			if (val.getClass() != pval.getClass()) {
				processDiff(DIFF_KEY + key + "' values class differs"
						+ diffMeRef(pval.getClass(), val.getClass()));
				if (failFast)
					return;
				continue;
			}
			if (val instanceof Plist) {
				int before = nIssues;
				// entry is dict
				diffDict((Plist) val, (Plist) pval, skip, digits);
				if (before == nIssues)
					continue;
				reportDiff(DIFF_KEY + key + "' dicts differ.");
				if (failFast)
					return;
				continue;
			}
			if (val instanceof List) {
				int before = nIssues;
				// entry is array
				@SuppressWarnings("unchecked")
				List<Object> lval = (List<Object>) val;
				@SuppressWarnings("unchecked")
				List<Object> lpval = (List<Object>) pval;
				diffArray(lval, lpval, skip, digits);
				if (before == nIssues)
					continue;
				reportDiff(DIFF_KEY + key + "' arrays differ.");
				if (failFast)
					return;
				continue;
			}
			if (val instanceof String) {
				if (((String) val).equals(pval))
					continue;
				processDiff(DIFF_KEY + key + "' strings differ" + diffMeRef(pval, val));
				if (failFast)
					return;
				continue;
			}
			if (val instanceof Integer) {
				if (((Integer) val).equals(pval))
					continue;
				processDiff(DIFF_KEY + key + "' integers differ" + diffMeRef(pval, val));
				if (failFast)
					return;
				continue;
			}
			if (val instanceof Double) {
				if (((Double) val).equals(pval))
					continue;
				checkRounding((Double) val, (Double) pval, digits);
				processDiff(DIFF_KEY + key + "' reals differ" + diffMeRefDelta((Double) pval, (Double) val));
				if (failFast)
					return;
				continue;
			}
			if (val instanceof Boolean) {
				if (((Boolean) val).equals(pval))
					continue;
				processDiff(DIFF_KEY + key + "' booleans differ" + diffMeRef(pval, val));
				if (failFast)
					return;
				continue;
			}
			processDiff(DIFF_KEY + key + "' unknown value type (class: " + val.getClass() + ")");
			if (failFast)
				return;
		}
	}

	/**
	 * Helper method to compare two plist-arrays.
	 *
	 * @param reference the reference array
	 * @param array     the array to check
	 * @param skip      the collection of keys to skip
	 * @param digits    the number of significant digits, see
	 *                  {@link #checkRounding(Double, Double, int)}
	 */
	private void diffArray(List<Object> reference, List<Object> array, Collection<String> skip, int digits) {
		if (reference.size() != array.size()) {
			processDiff(
					"arrays differ in size" + diffMeRef(array.size(), reference.size()));
			return;
		}
		int i = -1;
		for (Object ele : reference) {
			Object pele = array.get(++i);
			if (ele.getClass() != pele.getClass()) {
				processDiff(
						"array classes differ" + diffMeRef(pele.getClass(), ele.getClass()));
				if (failFast)
					return;
				continue;
			}
			if (ele instanceof Plist) {
				// entry is dict
				diffDict((Plist) ele, (Plist) pele, skip, digits);
				continue;
			}
			if (ele instanceof List) {
				// entry is array
				@SuppressWarnings("unchecked")
				List<Object> lele = (List<Object>) ele;
				@SuppressWarnings("unchecked")
				List<Object> lpele = (List<Object>) pele;
				diffArray(lele, lpele, skip, digits);
				continue;
			}
			if (ele instanceof String) {
				if (((String) ele).equals(pele))
					continue;
				processDiff(diffArray("string", i) + diffMeRef(pele, ele));
				if (failFast)
					return;
				continue;
			}
			if (ele instanceof Integer) {
				if (((Integer) ele).equals(pele))
					continue;
				processDiff(diffArray("integer", i) + diffMeRef(pele, ele));
				if (failFast)
					return;
				continue;
			}
			if (ele instanceof Double) {
				if (((Double) ele).equals(pele))
					continue;
				checkRounding((Double) ele, (Double) pele, digits);
				processDiff(diffArray("real", i) + diffMeRefDelta((Double) pele, (Double) ele));
				if (failFast)
					return;
				continue;
			}
			if (ele instanceof Boolean) {
				if (((Boolean) ele).equals(pele))
					continue;
				processDiff(diffArray("boolean", i) + diffMeRef(pele, ele));
				if (failFast)
					return;
				continue;
			}
			processDiff("array of unknown type (class: " + ele.getClass() + ")");
			if (failFast)
				return;
		}
	}

	/**
	 * The number of significant digits. This is used to distinguish between minor
	 * numerical issues and major differences.
	 * <p>
	 * <strong>Note:</strong> calibrated against observed JRE-vs-GWT differences,
	 * presumably from platform differences in the ULPs of {@code Math.exp} and
	 * similar functions, accumulated over many integration steps.
	 */
	public static final int PRECISION_DIGITS = 10;

	/**
	 * Check if the difference between <code>ref</code> and <code>check</code> is
	 * due to rounding errors. The comparison is scale aware, i.e. it tolerates an
	 * absolute difference of up to {@code 10^-digits} relative to the magnitude of
	 * <code>ref</code>/<code>check</code>, rather than a fixed absolute tolerance.
	 * This matters because state variables in EvoLudo can legitimately span many
	 * orders of magnitude, e.g. from vanishingly small frequencies to densities
	 * that have diverged to huge but finite values in an unstable/blown-up model.
	 * <p>
	 * <strong>Note:</strong> a magnitude of at least <code>1.0</code> is assumed
	 * to avoid an ever-shrinking, and eventually meaningless, tolerance for values
	 * close to zero.
	 *
	 * @param ref    the reference value
	 * @param check  the value to check
	 * @param digits the number of significant digits
	 */
	private void checkRounding(Double ref, Double check, int digits) {
		double diff = Math.abs(ref - check);
		double magnitude = Math.max(Math.max(Math.abs(ref), Math.abs(check)), 1.0);
		if (diff <= magnitude * Combinatorics.pow(10.0, -digits))
			nNumerical++;
	}

	/**
	 * The number of issues found. See {@link #failFast} for why this is
	 * {@code transient}.
	 */
	private transient int nIssues;

	/**
	 * The number of numerical issues found. See {@link #failFast} for why this
	 * is {@code transient}.
	 */
	private transient int nNumerical;

	/**
	 * The number of times a particular type of issue is reported before skipping
	 * any further ones. See {@link #failFast} for why this is {@code transient}.
	 */
	private transient int nRepeat;

	/**
	 * The previous message. See {@link #failFast} for why this is
	 * {@code transient}.
	 */
	private transient String prevmsg;

	/**
	 * The number of times the previous message was repeated. See
	 * {@link #failFast} for why this is {@code transient}.
	 */
	private transient int repeat;

	/**
	 * Process a difference.
	 * 
	 * @param msg the message to report
	 */
	private void processDiff(String msg) {
		nIssues++;
		reportDiff(msg);
	}

	/**
	 * Report a difference. Nothing is reported if the message is a repetition of
	 * the previous message and {@code nRepeat} has been reached. If messages have
	 * been skipped a summary is reported before continuing with the next issue.
	 * 
	 * @param msg the message to report
	 */
	private void reportDiff(String msg) {
		if (prevmsg == null || !msg.startsWith(prevmsg)) {
			// arrays are most likely candidates for excessive repeated messages
			// 'array real[' is the shortest header - use first 11 characters
			prevmsg = msg.substring(0, 11);
			if (repeat > nRepeat && LOGGER.isLoggable(Level.WARNING))
				LOGGER.warning("The previous message was reported a total of " + repeat + " times.");
			repeat = 1;
		} else {
			if (repeat++ > nRepeat)
				return;
		}
		if (nRepeat > 0 && LOGGER.isLoggable(Level.WARNING))
			LOGGER.warning(msg);
	}

	/**
	 * Utility method to encode <code>boolean</code> with tag <code>key</code>.
	 * 
	 * @param key  tag name
	 * @param bool <code>boolean</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, boolean bool) {
		return KEY_OPEN + key + KEY_CLOSE + "<" + (bool ? "true" : "false") + "/>\n";
	}

	/**
	 * Utility method to encode <code>int</code> with tag <code>key</code>.
	 * 
	 * @param key     tag name
	 * @param integer <code>int</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, int integer) {
		return KEY_OPEN + key + KEY_CLOSE + INTEGER_OPEN + integer + INTEGER_CLOSE;
	}

	/**
	 * Utility method to encode <code>double</code> with tag <code>key</code>.
	 * <p>
	 * <strong>Notes:</strong>
	 * <ul>
	 * <li>floating point values are saved as {@code long}'s (bit strings) to avoid
	 * rounding errors when saving/restoring the state of the model.
	 * <li>cannot use {@code Double.toHexString(real)} because GWT does not
	 * implement it.
	 * </ul>
	 * 
	 * @param key  tag name
	 * @param real <code>double</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, double real) {
		return KEY_OPEN + key + KEY_CLOSE + REAL_OPEN + Long.toString(Double.doubleToLongBits(real)) + REAL_CLOSE;
	}

	/**
	 * Utility method to encode <code>String</code> with tag <code>key</code>.
	 * 
	 * @param key    tag name
	 * @param string <code>String</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, String string) {
		return KEY_OPEN + key + KEY_CLOSE + STRING_OPEN + XMLCoder.encode(string) + STRING_CLOSE;
	}

	/**
	 * Utility method to encode <code>int</code> array with tag <code>key</code>.
	 * 
	 * @param key   tag name
	 * @param array <code>int[]</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, int[] array) {
		return KEY_OPEN + key + KEY_CLOSE + encodeArray(array);
	}

	/**
	 * Utility method to encode first <code>len</code> entries of <code>int</code>
	 * array with tag <code>key</code>.
	 * 
	 * @param key   tag name
	 * @param array <code>int[]</code> value
	 * @param len   number elements to encode
	 * @return encoded String
	 */
	public static String encodeKey(String key, int[] array, int len) {
		return KEY_OPEN + key + KEY_CLOSE + encodeArray(array, len);
	}

	/**
	 * Utility method to encode <code>double</code> array with tag <code>key</code>.
	 * <p>
	 * <strong>Note:</strong> floating point values are saved as bit strings to
	 * avoid rounding errors when saving/restoring the state of the model.
	 * 
	 * @param key   tag name
	 * @param array <code>double[]</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, double[] array) {
		return KEY_OPEN + key + KEY_CLOSE + encodeArray(array);
	}

	/**
	 * Utility method to encode first <code>len</code> entries of
	 * <code>double</code> array with tag <code>key</code>.
	 * <p>
	 * <strong>Note:</strong> floating point values are saved as bit strings to
	 * avoid rounding errors when saving/restoring the state of the model.
	 * 
	 * @param key   tag name
	 * @param array <code>double[]</code> value
	 * @param len   number elements to encode
	 * @return encoded String
	 */
	public static String encodeKey(String key, double[] array, int len) {
		return KEY_OPEN + key + KEY_CLOSE + encodeArray(array, len);
	}

	/**
	 * Utility method to encode <code>double</code> matrix with tag
	 * <code>key</code>.
	 * <p>
	 * <strong>Note:</strong> floating point values are saved as bit strings to
	 * avoid rounding errors when saving/restoring the state of the model.
	 * 
	 * @param key    tag name
	 * @param matrix <code>double[][]</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, double[][] matrix) {
		return KEY_OPEN + key + KEY_CLOSE + encodeArray(matrix);
	}

	/**
	 * Utility method to encode <code>String</code> array with tag <code>key</code>.
	 * 
	 * @param key   tag name
	 * @param array <code>String[]</code> value
	 * @return encoded String
	 */
	public static String encodeKey(String key, String[] array) {
		return KEY_OPEN + key + KEY_CLOSE + encodeArray(array);
	}

	/**
	 * Utility method to encode first <code>len</code> entries of
	 * <code>String</code> array with tag <code>key</code>.
	 * 
	 * @param key   tag name
	 * @param array <code>String[]</code> value
	 * @param len   number elements to encode
	 * @return encoded String
	 */
	public static String encodeKey(String key, String[] array, int len) {
		return KEY_OPEN + key + KEY_CLOSE + encodeArray(array, len);
	}

	/**
	 * Helper method to encode <code>int</code> array
	 * 
	 * @param array <code>int[]</code> value
	 * @return encoded String
	 */
	private static String encodeArray(int[] array) {
		StringBuilder plist = new StringBuilder(ARRAY_OPEN);
		for (int a : array)
			plist.append(INTEGER_OPEN)
					.append(a)
					.append(INTEGER_CLOSE);
		return plist.append(ARRAY_CLOSE).toString();
	}

	/**
	 * Helper method to encode first <code>len</code> elements of <code>int</code>
	 * array
	 * 
	 * @param array <code>int[]</code> value
	 * @param len   number elements to encode
	 * @return encoded String
	 */
	private static String encodeArray(int[] array, int len) {
		StringBuilder plist = new StringBuilder(ARRAY_OPEN);
		for (int n = 0; n < len; n++)
			plist.append(INTEGER_OPEN)
					.append(array[n])
					.append(INTEGER_CLOSE);
		return plist.append(ARRAY_CLOSE).toString();
	}

	/**
	 * Helper method to encode <code>double</code> array
	 * <p>
	 * <strong>Note:</strong> floating point values are saved as bit strings to
	 * avoid rounding errors when saving/restoring the state of the model.
	 * 
	 * @param array <code>double[]</code> value
	 * @return encoded String
	 */
	private static String encodeArray(double[] array) {
		StringBuilder plist = new StringBuilder(ARRAY_OPEN);
		for (double a : array)
			plist.append(REAL_OPEN)
					.append(Long.toString(Double.doubleToLongBits(a)))
					.append(REAL_CLOSE);
		return plist.append(ARRAY_CLOSE).toString();
	}

	/**
	 * Helper method to encode first <code>len</code> elements of
	 * <code>double</code> array
	 * <p>
	 * <strong>Note:</strong> floating point values are saved as bit strings to
	 * avoid rounding errors when saving/restoring the state of the model.
	 * 
	 * @param array <code>double[]</code> value
	 * @param len   number elements to encode
	 * @return encoded String
	 */
	private static String encodeArray(double[] array, int len) {
		StringBuilder plist = new StringBuilder(ARRAY_OPEN);
		for (int n = 0; n < len; n++)
			plist.append(REAL_OPEN)
					.append(Long.toString(Double.doubleToLongBits(array[n])))
					.append(REAL_CLOSE);
		return plist.append(ARRAY_CLOSE).toString();
	}

	/**
	 * Helper method to encode <code>double</code> matrix
	 * 
	 * @param array <code>double[][]</code> value
	 * @return encoded String
	 */
	private static String encodeArray(double[][] array) {
		StringBuilder plist = new StringBuilder(ARRAY_OPEN);
		for (double[] a : array)
			plist.append(encodeArray(a));
		return plist.append(ARRAY_CLOSE).toString();
	}

	/**
	 * Helper method to encode <code>String</code> array
	 * 
	 * @param array <code>String[]</code> value
	 * @return encoded String
	 */
	private static String encodeArray(String[] array) {
		StringBuilder plist = new StringBuilder(ARRAY_OPEN);
		for (String a : array)
			plist.append(STRING_OPEN)
					.append(XMLCoder.encode(a))
					.append(STRING_CLOSE);
		return plist.append(ARRAY_CLOSE).toString();
	}

	/**
	 * Helper method to encode first <code>len</code> elements of
	 * <code>String</code> array
	 * 
	 * @param array <code>String[]</code> value
	 * @param len   number elements to encode
	 * @return encoded String
	 */
	private static String encodeArray(String[] array, int len) {
		StringBuilder plist = new StringBuilder(ARRAY_OPEN);
		for (int n = 0; n < len; n++)
			plist.append(STRING_OPEN)
					.append(XMLCoder.encode(array[n]))
					.append(STRING_CLOSE);
		return plist.append(ARRAY_CLOSE).toString();
	}

	/**
	 * The typical width of a terminal. Strings that differ are printed on
	 * separate lines if they are too long to fit on a single line together, see
	 * {@link #diffMeRef(Object, Object)}.
	 */
	private static final int DIFF_LINE_LENGTH = 80;

	/**
	 * Helper method for formatting output of differences in plists. The result is
	 * appended to the description of the difference. Usually, both values are
	 * printed on the same line, separated by a space from the description. Long
	 * strings, whose combined length exceeds {@link #DIFF_LINE_LENGTH}, are each
	 * printed on a separate line to simplify comparisons.
	 *
	 * @param me  the object that failed comparison
	 * @param ref the reference object
	 * @return formatted string with the difference
	 */
	private String diffMeRef(Object me, Object ref) {
		if (me instanceof String && ref instanceof String) {
			String meStr = (String) me;
			String refStr = (String) ref;
			if (meStr.length() + refStr.length() > DIFF_LINE_LENGTH)
				return "\n(me: " + meStr + ",\nref: " + refStr + ")";
		}
		return " (me: " + me + ", ref: " + ref + ")";
	}

	/**
	 * Helper method for formatting output of differences in plists optimized for
	 * {@code Double} to also show the numerical difference. The result is
	 * appended to the description of the difference, separated by a space.
	 * 
	 * @param me  the object that failed comparison
	 * @param ref the reference object
	 * @return formatted string
	 */
	private String diffMeRefDelta(Double me, Double ref) {
		return " (me: " + me + ", ref: " + ref + ", Δ: "
				+ (me - ref) + ")";
	}

	/**
	 * Helper method for formatting output of differences in arrays.
	 * 
	 * @param type the type of the array
	 * @param idx  the index of the entry
	 * @return formatted string
	 */
	private String diffArray(String type, int idx) {
		return "array " + type + "[" + idx + "] differs";
	}

	/**
	 * Utility method to convert a list of <code>Integer</code>'s to an array of
	 * <code>int</code>'s.
	 * 
	 * @param list {@code List<Integer>} value
	 * @return <code>int[]</code> array
	 */
	public static int[] list2int(List<Integer> list) {
		return list.stream().mapToInt(Integer::intValue).toArray();
	}

	/**
	 * Utility method to convert a list of <code>Double</code>'s to an array of
	 * <code>double</code>'s.
	 * 
	 * @param list {@code List<Double>} value
	 * @return <code>double[]</code> array
	 */
	public static double[] list2double(List<Double> list) {
		return list.stream().mapToDouble(Double::doubleValue).toArray();
	}
}
