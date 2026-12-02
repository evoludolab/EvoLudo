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

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.logging.ConsoleHandler;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Compact formatter for log messages on the terminal. Each record is printed on
 * a single line, which replaces the default two line format of
 * {@link java.util.logging.SimpleFormatter}, whose first line with the time
 * stamp and the source class and method is mostly noise. Labels and colors
 * match the GUI consoles:
 * <ul>
 * <li>errors ({@code SEVERE}): {@link EvoLudo#LOG_LABEL_ERROR}, red</li>
 * <li>warnings: {@link EvoLudo#LOG_LABEL_WARNING}, yellow</li>
 * <li>debugging ({@code FINE}, {@code FINER}, {@code FINEST}):
 * {@link EvoLudo#LOG_LABEL_DEBUG}, blue</li>
 * <li>all other messages: no label, default color</li>
 * </ul>
 * Colors are ANSI escape codes and are suppressed if the environment variable
 * {@code NO_COLOR} is set (see <a href="https://no-color.org">no-color.org</a>).
 *
 * @see #install()
 */
public class ConsoleLogFormatter extends Formatter {

	/**
	 * ANSI escape code for red text (errors).
	 */
	private static final String ANSI_RED = "\033[0;31m";

	/**
	 * ANSI escape code for yellow text (warnings).
	 */
	private static final String ANSI_YELLOW = "\033[0;33m";

	/**
	 * ANSI escape code for blue text (debugging).
	 */
	private static final String ANSI_BLUE = "\033[0;34m";

	/**
	 * ANSI escape code to reset the text style.
	 */
	private static final String ANSI_RESET = "\033[0m";

	/**
	 * The flag to indicate whether the formatter has been installed already.
	 */
	private static boolean installed = false;

	/**
	 * The flag to indicate whether messages are colored.
	 */
	private final boolean useColor = System.getenv("NO_COLOR") == null;

	/**
	 * Install the compact formatter on all console handlers of the root logger.
	 * Repeated calls have no effect.
	 */
	public static synchronized void install() {
		if (installed)
			return;
		installed = true;
		ConsoleLogFormatter formatter = new ConsoleLogFormatter();
		for (Handler handler : Logger.getLogger("").getHandlers()) {
			if (handler instanceof ConsoleHandler)
				handler.setFormatter(formatter);
		}
	}

	@Override
	public String format(LogRecord log) {
		int level = log.getLevel().intValue();
		String label = "";
		String color = null;
		if (level >= Level.SEVERE.intValue()) {
			label = EvoLudo.LOG_LABEL_ERROR;
			color = ANSI_RED;
		} else if (level >= Level.WARNING.intValue()) {
			label = EvoLudo.LOG_LABEL_WARNING;
			color = ANSI_YELLOW;
		} else if (level <= Level.FINE.intValue()) {
			label = EvoLudo.LOG_LABEL_DEBUG;
			color = ANSI_BLUE;
		}
		StringBuilder sb = new StringBuilder();
		boolean colored = useColor && color != null;
		if (colored)
			sb.append(color);
		sb.append(label).append(formatMessage(log));
		if (colored)
			sb.append(ANSI_RESET);
		sb.append(System.lineSeparator());
		Throwable thrown = log.getThrown();
		if (thrown != null) {
			StringWriter sw = new StringWriter();
			thrown.printStackTrace(new PrintWriter(sw));
			sb.append(sw);
		}
		return sb.toString();
	}
}
