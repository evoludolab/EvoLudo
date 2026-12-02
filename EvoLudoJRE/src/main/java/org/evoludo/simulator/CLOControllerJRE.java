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

import java.util.ArrayList;

import org.evoludo.math.ArrayMath;
import org.evoludo.util.CLOption;
import org.evoludo.util.Plist;

/**
 * Command line option controller for the JRE. In addition to the generic
 * pre-processing of {@link CLOController} it handles restoring saved states
 * with {@code --restore}: the options stored with the state are merged with the
 * options on the command line before parsing, and the state itself is kept
 * until the model has been reset, see {@link EvoLudoJRE#modelResetOrRestore()}.
 *
 * @see EvoLudoJRE#cloRestore
 */
public class CLOControllerJRE extends CLOController {

	/**
	 * The JRE engine owning this controller.
	 */
	private final EvoLudoJRE jre;

	/**
	 * The name of the file with the state to restore, or {@code null} if no
	 * restore is pending.
	 */
	private String restoreName = null;

	/**
	 * The state to restore, or {@code null} if no restore is pending.
	 */
	private Plist restoreState = null;

	/**
	 * The name of the file from which the state was successfully restored, or
	 * {@code null} if no state was restored.
	 */
	private String restoredName = null;

	/**
	 * Create a new controller for the JRE engine {@code jre}.
	 * <p>
	 * <strong>Note:</strong> the controller is created while the engine is under
	 * construction. Hence, fields of the engine must not be accessed here.
	 *
	 * @param jre the JRE engine
	 */
	public CLOControllerJRE(EvoLudoJRE jre) {
		super(jre);
		this.jre = jre;
	}

	/**
	 * {@inheritDoc}
	 * <dl>
	 * <dt>{@code --restore <filename>}</dt>
	 * <dd>load the options stored in {@code filename} and merge them with the
	 * options on the command line. Options on the command line take precedence.
	 * The stored state is restored with the first reset after parsing, see
	 * {@link EvoLudoJRE#modelResetOrRestore()}.</dd>
	 * </dl>
	 */
	@Override
	public String[] preprocessCLO(String[] cloarray) {
		// forget previously restored state; set again once restored
		restoredName = null;
		String restoreOption = jre.cloRestore.getName();
		for (int i = 0; i < cloarray.length; i++) {
			String param = cloarray[i];
			if (!param.startsWith(restoreOption))
				continue;
			cloarray = ArrayMath.drop(cloarray, i);
			String[] stored = readRestoreOptions(CLOption.stripKey(restoreOption, param).trim());
			if (stored != null)
				cloarray = mergeOptions(stored, cloarray);
			break;
		}
		// once restore is checked pre-processing of command line arguments can proceed
		return super.preprocessCLO(cloarray);
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * A restore is pending after {@code --restore} was parsed and until the state
	 * is restored, see {@link #restore()}.
	 */
	@Override
	public boolean isRestorePending() {
		return restoreName != null;
	}

	/**
	 * Get the name of the file with the state to restore.
	 *
	 * @return the name of the file or {@code null} if no restore is pending
	 */
	public String getRestoreName() {
		return restoreName;
	}

	/**
	 * Get the name of the file from which the state was successfully restored.
	 *
	 * @return the name of the file or {@code null} if no state was restored
	 */
	public String getRestoredName() {
		return restoredName;
	}

	/**
	 * Restore the pending state. Must be called after the model is reset, which
	 * would otherwise discard the restored state.
	 *
	 * @return {@code true} if the state was restored successfully
	 *
	 * @see EvoLudoJRE#modelResetOrRestore()
	 */
	public boolean restore() {
		if (restoreState == null) {
			jre.logWarning("no state to restore.");
			return false;
		}
		boolean success = jre.restoreState(restoreState);
		restoredName = (success ? restoreName : null);
		if (!success)
			jre.logWarning("failed to restore state in '" + restoreName + "'");
		restoreName = null;
		restoreState = null;
		return success;
	}

	/**
	 * Read the state stored in the file {@code name} and return the options stored
	 * with the state. The state is kept for restoring after the options are parsed
	 * and the model is reset, see {@link #restore()}.
	 *
	 * @param name the name of the file with the stored state
	 * @return the stored options or {@code null} if the state cannot be read
	 */
	@SuppressWarnings("java:S8786") // \s and '-' are disjoint, no backtracking hazard
	private String[] readRestoreOptions(String name) {
		restoreName = null;
		restoreState = null;
		if (name.isEmpty()) {
			jre.logWarning("file name to restore state missing - ignored.");
			return null;
		}
		Plist state = jre.readPlist(name);
		if (state.isEmpty())
			return null;
		String options = (String) state.get("CLO");
		if (options == null) {
			jre.logWarning("state in '" + name + "' corrupt (CLO key missing) - ignored.");
			return null;
		}
		restoreName = name;
		restoreState = state;
		String[] clos = options.trim().split("\\s+--");
		// strip '--' from first argument
		if (clos[0].startsWith("--"))
			clos[0] = clos[0].substring(2);
		return clos;
	}

	/**
	 * Merge the options {@code stored} with a state with the options
	 * {@code cloarray} provided on the command line. Options on the command line
	 * take precedence, i.e. stored options are dropped if the same option is
	 * provided on the command line. The output options {@code --data} and
	 * {@code --export} are alternatives, i.e. if either is provided on the command
	 * line, both are dropped from the stored options. Stored {@code --restore}
	 * options are always dropped because the state is already being restored.
	 *
	 * @param stored   the options stored with the state
	 * @param cloarray the options provided on the command line
	 * @return the merged options
	 */
	private String[] mergeOptions(String[] stored, String[] cloarray) {
		String restoreOption = jre.cloRestore.getName();
		String dataOption = jre.cloData.getName();
		String exportOption = jre.cloExport.getName();
		boolean hasOutput = false;
		for (String param : cloarray) {
			String name = optionName(param);
			if (name.equals(dataOption) || name.equals(exportOption)) {
				hasOutput = true;
				break;
			}
		}
		ArrayList<String> merged = new ArrayList<>();
		for (String option : stored) {
			String name = optionName(option);
			if (name.equals(restoreOption))
				continue;
			if (hasOutput && (name.equals(dataOption) || name.equals(exportOption)))
				continue;
			boolean overridden = false;
			for (String param : cloarray) {
				if (optionName(param).equals(name)) {
					overridden = true;
					break;
				}
			}
			if (!overridden)
				merged.add(option);
		}
		return ArrayMath.merge(merged.toArray(new String[0]), cloarray);
	}

	/**
	 * Get the name of the option {@code option}, i.e. its first word, without
	 * leading dashes and arguments.
	 *
	 * @param option the option with arguments
	 * @return the name of the option
	 */
	private static String optionName(String option) {
		String name = option.trim();
		while (name.startsWith("-"))
			name = name.substring(1);
		return name.split("[\\s=]", 2)[0];
	}
}
