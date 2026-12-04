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

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Iterator over tags in <code>plist</code>-string.
 * 
 * @author Christoph Hauert
 */
public class PlistReader implements Iterator<PlistTag> {

	/**
	 * Tag identifying DOCTYPE declaration.
	 */
	static final String DOCTYPE_TAG = "<!DOCTYPE";

	/**
	 * Tag identifying start of XML declaration.
	 */
	static final String XML_TAG = "<?xml";

	/**
	 * Number of lines read in <code>plist</code>-string.
	 */
	int read;

	/**
	 * The <code>plist</code>-string.
	 */
	String src;

	/**
	 * Current read position in {@link #src}. Advancing an index, rather than
	 * cutting off the part read, keeps parsing linear in the length of the
	 * <code>plist</code>-string.
	 */
	int pos;

	/**
	 * Name of root tag as specified in DOCTYPE declaration
	 */
	String root;

	/**
	 * <code>true</code> if done reading the <code>plist</code>-string.
	 */
	boolean done = false;

	/**
	 * Next tag.
	 */
	PlistTag tag;

	/**
	 * Buffered tag to return on the next {@link #next()} call.
	 */
	PlistTag buffered;

	/**
	 * <code>true</code> if no processing has occurred yet. In particular this means
	 * that the header has not yet been parsed.
	 * 
	 * @see #parseHeader()
	 */
	boolean isVirgin = true;

	// NOTE: reading an actual plist-file is not compatible with GWT. A subclass
	// PlistReaderJRE could provide readers for a BufferedReader object.
	//
	// BufferedReader xmlbuf;
	//
	// /**
	// * Create reader for <code>plist</code>-string provided through
	// * <code>xmlbuf</code>.
	// *
	// * @param xmlbuf buffer for reading <code>plist</code>-string
	// * @throws NullPointerException if <code>null</code> buffer provided
	// */
	// public PlistReader(BufferedReader xmlbuf) throws NullPointerException {
	// if( xmlbuf==null )
	// throw new NullPointerException("no plist as input stream provided.");
	// this.xmlbuf = xmlbuf;
	// read = 0;
	// }

	/**
	 * Create reader for <code>plist</code>-string.
	 * 
	 * @param string input <code>plist</code>-string
	 * @throws NullPointerException if <code>null</code> string provided
	 */
	public PlistReader(String string) {
		src = Objects.requireNonNull(string, "no plist as input provided.");
		pos = 0;
		read = 0;
	}

	/**
	 * Parse (and discard) header of <code>plist</code>-string. Performs only very
	 * rudimentary sanity checks.
	 */
	protected void parseHeader() {
		String name;
		String attributes;
		// read preamble
		int start = src.indexOf(XML_TAG, pos);
		int end = src.indexOf("?>", pos);
		if (start >= 0 && end > start) {
			// read attributes of xml tag
			// attributes = src.substring(start+"<?xml".length(), end).trim();
			// parse version
			pos = end + "?>".length();
			skipWhitespace();
		}
		start = src.indexOf(DOCTYPE_TAG, pos);
		int sidx = DOCTYPE_TAG.length();
		end = src.indexOf('>', pos + sidx);
		if (start >= 0 && end > start) {
			attributes = src.substring(start + sidx, end).trim();
			// parse doctype
			int idx = attributes.indexOf(' ');
			root = attributes.substring(0, idx);
			pos = end + 1;
		}
		skipComments();
		name = src.substring(pos + 1, src.indexOf('>', pos)).trim();
		// opening tags extend only to the first whitespace - after that there are
		// arguments
		int arg = name.indexOf(' ');
		if (arg > 0) {
			// read attributes of root tag
			// attributes = name.substring(arg);
			name = name.substring(0, arg);
		}
		if (root == null)
			root = name;
		else {
			// the root tag needs to be declared in the doctype tag
			if (!root.equals(name)) {
				// this is inconsistent... fail!
				done = true;
			}
		}
		isVirgin = false;
	}

	@Override
	public boolean hasNext() {
		if (buffered != null) {
			tag = buffered;
			buffered = null;
			return true;
		}
		String name;
		String attributes = null;
		String value = null;
		boolean selfclosing = false;
		tag = null;
		if (done)
			return false;

		skipComments();

		// sanity check
		if (pos >= src.length() || src.charAt(pos) != '<') {
			done = true;
			return false;
		}

		// on first call read/parse header
		if (isVirgin)
			parseHeader();

		// check if it is a (self) closing tag
		int end = src.indexOf('>', pos) + 1;
		int tagend = end - 1;
		if (src.charAt(tagend - 1) == '/') {
			selfclosing = true;
			tagend--;
		}
		name = src.substring(pos + 1, tagend).trim();

		// is this an opening tag
		if (!selfclosing && name.charAt(0) != '/') {
			// check attributes
			int arg = name.indexOf(' ');
			if (arg > 0) {
				attributes = name.substring(arg);
				name = name.substring(0, arg);
			}
			// check next closing tag
			int close = src.indexOf("</", end);
			String closingtag = "</" + name + ">";
			if (close >= 0 && close == src.indexOf(closingtag, close)) {
				value = src.substring(end, close);
				end = close + closingtag.length();
			}
		}
		tag = new PlistTag(name, attributes, value, selfclosing);
		pos = end;
		skipWhitespace();
		return true;
	}

	@Override
	public PlistTag next() {
		if (tag == null && !hasNext()) {
			throw new NoSuchElementException("No more elements in PlistReader.");
		}
		return tag;
	}

	/**
	 * Utility method to skip comments in <code>plist</code>-string.
	 */
	private void skipComments() {
		skipWhitespace();
		while (src.startsWith("<!--", pos)) {
			int end = src.indexOf("-->", pos);
			if (end < 0) {
				// unterminated comment: nothing left to read
				pos = src.length();
				return;
			}
			pos = end + "-->".length();
			skipWhitespace();
		}
	}

	/**
	 * Utility method to advance the read position past any whitespace, in the
	 * sense of {@link String#trim()}, in <code>plist</code>-string.
	 */
	private void skipWhitespace() {
		int len = src.length();
		while (pos < len && src.charAt(pos) <= ' ')
			pos++;
	}

	/**
	 * Return line number of last line read. This is mainly useful to provide some
	 * context in case an error or inconsistency is encountered.
	 * 
	 * @return last line read
	 */
	public int getLine() {
		return read;
	}

	/**
	 * Push a tag to the stream and return it on the next {@link #next()} call.
	 * 
	 * @param aTag the tag to push back
	 */
	void pushTag(PlistTag aTag) {
		if (aTag == null)
			return;
		buffered = aTag;
		done = false;
	}

	// NOTE: reading an actual plist-file is not compatible with GWT. This closes
	// the buffer provided by a BufferedReader object and leaves us with a stale
	// PlistReader object that cannot easily be re-animated...
	//
	// /**
	// * Close buffer that provided <code>plist</code>-string.
	// */
	// public void close() {
	// try {
	// xmlbuf.close();
	// }
	// catch( IOException ioe ) {
	// // ignore exception - who cares if we can't close the stream?
	// }
	// done = true;
	// tag = null;
	// read = -1;
	// }
}
