package com.github.skjolber.xmlfilter.filter.path;

import java.util.List;

/**
 * Names to match at a single level, with lookup tables. The tables only depend on the names, so this can be 
 * shared by all path items which match the same names in the same order. Not modified after construction.
 */

public class PathNames {

	protected final String[] names;
	protected final char[][] nameChars;

	/** {@code charDispatch[c]} lists the indices {@code i} where {@code nameChars[i][0] & 0xFF == c}. */
	protected final int[][] charDispatch;

	public PathNames(List<String> names) {
		this(names.toArray(new String[names.size()]));
	}

	public PathNames(String[] names) {
		this.names = names.clone();
		this.nameChars = PathItem.toChars(this.names);
		this.charDispatch = PathItem.buildCharDispatch(this.nameChars);
	}

	public int size() {
		return names.length;
	}

}
