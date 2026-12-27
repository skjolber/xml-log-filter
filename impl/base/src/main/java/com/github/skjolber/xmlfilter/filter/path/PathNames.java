package com.github.skjolber.xmlfilter.filter.path;

import java.util.Arrays;
import java.util.List;

/**
 * Names to match at a single level, with lookup tables. The tables only depend on the names, so this can be 
 * shared by all path items which match the same names in the same order. Not modified after construction.
 */

public class PathNames {

	final String[] names;
	final char[][] nameChars;

	/** {@code charDispatch[c]} lists the indices {@code i} where {@code nameChars[i][0] & 0xFF == c}. */
	final int[][] charDispatch;

	public PathNames(List<String> names) {
		this(names.toArray(new String[names.size()]));
	}

	public PathNames(String[] names) {
		this.names = names.clone();
		this.nameChars = PathItem.toChars(this.names);
		this.charDispatch = PathItem.buildCharDispatch(this.nameChars);
	}

	/**
	 * Check whether these are the names, in the same order.
	 */

	boolean isNames(List<String> names) {
		return names.equals(Arrays.asList(this.names));
	}

	public int size() {
		return names.length;
	}

}
