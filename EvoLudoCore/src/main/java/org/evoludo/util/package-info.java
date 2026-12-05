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

/**
 * Utilities for parsing command line options, saving and restoring states,
 * and formatting output.
 * <p>
 * {@link CLOParser} parses options in the style of UNIX command lines; classes
 * that offer options implement {@link CLOProvider}. States are saved to and
 * restored from plist files, which store floating point numbers as bit
 * patterns such that restored runs continue exactly where they were saved.
 * Further utilities format numbers, vectors and matrices, buffer recent
 * entries, and thin out long time series. In the browser, additional helpers
 * in {@code EvoLudoGWT} bridge to native JavaScript.
 */
package org.evoludo.util;
