package com.github.skjolber.xmlfilter.jmh.path;

import java.util.Random;

/**
 * Expressions with overlapping wildcards, and random documents to go with them. All parts of the path tree are visited.
 */

class OverlappingPaths {

	/** number of elements above the deepest and most shallow keys */
	private final int depth;
	private final int minDepth;
	private final String[] expressions;
	/** names of the elements above the keys, by level */
	private final String[][] names;
	private final Random random = new Random(1);

	/**
	 * @param set one of <br>
	 * deep-n: the same name at n different depths, i.e. <code>/r/x/id</code>, <code>/r/&#42;/x/id</code>, <code>/r/&#42;/&#42;/x/id</code> <br>
	 * keys-n-m: n keys at each of m levels, i.e. <code>/root/key0</code>, <code>/root/&#42;/key0</code>. Elements which match a key can also have child elements which match, so there is a lot to copy when merging. <br>
	 * sections-n: n sections with a key each, plus n keys in any section, i.e. <code>/root/section0/own0</code> and <code>/root/&#42;/key0</code>
	 */
	OverlappingPaths(String set) {
		String[] parts = set.split("-");
		int count = Integer.parseInt(parts[1]);
		switch(parts[0]) {
		case "deep" :
			minDepth = 2;
			depth = count + 2;
			expressions = new String[count];
			for(int i = 0; i < count; i++) {
				expressions[i] = "/r" + "/*".repeat(i) + "/x/id";
			}
			names = new String[depth][];
			for(int i = 0; i < depth; i++) {
				names[i] = i == 0 ? new String[] {"r"} : new String[] {"x", "y"};
			}
			break;
		case "keys" :
			minDepth = 1;
			depth = Integer.parseInt(parts[2]);
			expressions = new String[count * depth];
			for(int i = 0; i < expressions.length; i++) {
				expressions[i] = "/root" + "/*".repeat(i / count) + "/key" + i % count;
			}
			names = new String[depth][];
			for(int i = 0; i < depth; i++) {
				names[i] = i == 0 ? new String[] {"root"} : new String[] {"customer", "order", "product", "address"};
			}
			break;
		case "sections" :
			minDepth = 2;
			depth = 2;
			expressions = new String[2 * count];
			names = new String[][] {{"root"}, new String[count]};
			for(int i = 0; i < count; i++) {
				expressions[2 * i] = "/root/section" + i + "/own" + i;
				expressions[2 * i + 1] = "/root/*/key" + i;
				names[1][i] = "section" + i;
			}
			break;
		default : throw new IllegalArgumentException(set);
		}
	}

	String[] getExpressions() {
		return expressions;
	}

	/** Element names from the root and down to a value, at a random level */
	String[] nextPath() {
		int length = minDepth + random.nextInt(depth - minDepth + 1);
		String[] path = new String[length + 1];
		for(int i = 0; i < length; i++) {
			path[i] = pick(names[i]);
		}
		path[length] = nextKey();
		return path;
	}

	String nextDocument() {
		StringBuilder builder = new StringBuilder();
		appendElement(builder, 0);
		return builder.toString();
	}

	private void appendElement(StringBuilder builder, int level) {
		String name = pick(names[level]);
		String key = nextKey();
		builder.append('<').append(name).append('>');
		builder.append('<').append(key).append(">value</").append(key).append('>');
		if(level + 1 < depth) {
			int count = level == 0 || random.nextInt(3) == 0 ? 2 : 1;
			for(int i = 0; i < count; i++) {
				appendElement(builder, level + 1);
			}
		}
		builder.append("</").append(name).append('>');
	}

	/** A key from the expressions, or another key */
	private String nextKey() {
		if(random.nextInt(3) == 0) {
			return "other";
		}
		String expression = pick(expressions);
		return expression.substring(expression.lastIndexOf('/') + 1);
	}

	private String pick(String[] values) {
		return values[random.nextInt(values.length)];
	}
}
