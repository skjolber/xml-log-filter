package com.github.skjolber.xmlfilter.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.github.skjolber.indent.Indent;
import com.github.skjolber.indent.IndentBuilder;
import com.github.skjolber.xmlfilter.XmlFilter;
import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

/**
 * 
 * Random expressions and documents. The expected output is from comparing each element with one expression at a time.
 * 
 */

public class RandomXPathFilterTest {

	private static final int COUNT = 3000;
	private static final int DOCUMENTS = 4;

	private static final String ANONYMIZED = "[*****]";
	private static final String PRUNED = "<!-- [SUBTREE REMOVED] -->";

	// same first character, not ASCII, and the same first character if limited to 8 bits
	private static final String[] NAMES = {"name", "number", "a", "b", "\u00e5b", "\u01e5b"};
	private static final String[] ATTRIBUTES = {"k", "l"};

	private static final Indent INDENT = new IndentBuilder().build();

	private static class Expressions {
		private final List<String> anonymizes = new ArrayList<>();
		private final List<String> prunes = new ArrayList<>();

		private static boolean matches(String expression, List<String> path) {
			if(expression.startsWith("//")) {
				return expression.substring(2).equals(path.get(path.size() - 1));
			}
			String[] names = expression.substring(1).split("/");
			if(names.length != path.size()) {
				return false;
			}
			for(int i = 0; i < names.length; i++) {
				if(!names[i].equals("*") && !names[i].equals(path.get(i))) {
					return false;
				}
			}
			return true;
		}

		private static boolean matches(List<String> expressions, List<String> path) {
			for(String expression : expressions) {
				if(matches(expression, path)) {
					return true;
				}
			}
			return false;
		}

		private boolean matchesAttribute(List<String> path, String attribute) {
			for(String expression : anonymizes) {
				int index = expression.indexOf("/@");
				if(index != -1 && matches(expression.substring(0, index), path)) {
					String name = expression.substring(index + 2);
					if(name.equals("*") || name.equals(attribute)) {
						return true;
					}
				}
			}
			return false;
		}

		@Override
		public String toString() {
			return "anonymize " + anonymizes + ", prune " + prunes;
		}
	}

	private static String nextExpression(Random random, int maxDepth) {
		StringBuilder builder = new StringBuilder();
		int depth = 1 + random.nextInt(maxDepth);
		for(int i = 0; i < depth; i++) {
			builder.append('/').append(random.nextInt(3) == 0 ? "*" : pick(random, NAMES));
		}
		return builder.toString();
	}

	private static String pick(Random random, String[] values) {
		return values[random.nextInt(values.length)];
	}

	private static void appendElement(Random random, StringBuilder source, StringBuilder expected, Expressions expressions, List<String> path, boolean anonymize) {
		String name = pick(random, NAMES);
		path.add(name);

		source.append('<').append(name);
		expected.append('<').append(name);
		for(String attribute : ATTRIBUTES) {
			if(random.nextInt(3) == 0) {
				source.append(' ').append(attribute).append("=\"value\"");
				expected.append(' ').append(attribute).append("=\"").append(expressions.matchesAttribute(path, attribute) ? ANONYMIZED : "value").append('"');
			}
		}

		if(random.nextInt(5) == 0) {
			source.append("/>");
			expected.append("/>");
		} else {
			source.append('>');
			expected.append('>');

			boolean prune = Expressions.matches(expressions.prunes, path);
			if(prune) {
				expected.append(PRUNED);
			}
			anonymize = anonymize || Expressions.matches(expressions.anonymizes, path);

			// content below pruned elements is not in the expected output
			StringBuilder content = prune ? new StringBuilder() : expected;
			int children = path.size() < 6 ? random.nextInt(4) : 0;
			if(children == 0 || random.nextInt(3) == 0) {
				source.append("text");
				content.append(anonymize ? ANONYMIZED : "text");
			}
			for(int i = 0; i < children; i++) {
				appendElement(random, source, content, expressions, path, anonymize);
			}

			source.append("</").append(name).append('>');
			expected.append("</").append(name).append('>');
		}
		path.remove(path.size() - 1);
	}

	private static void assertFiltered(Random random, Expressions expressions, List<XmlFilter> filters) {
		for(int i = 0; i < DOCUMENTS; i++) {
			StringBuilder source = new StringBuilder();
			StringBuilder expected = new StringBuilder();
			appendElement(random, source, expected, expressions, new ArrayList<>(), false);

			for(XmlFilter filter : filters) {
				String output = filter.process(source.toString());
				if(filter.getClass().getSimpleName().contains("Indentation")) {
					output = output.replaceAll(">\\s+", ">").replaceAll("\\s+<", "<");
				}
				assertEquals(expected.toString(), output, () -> filter.getClass().getSimpleName() + " " + expressions + " for " + source);
			}
		}
	}

	@Test
	public void testMultipleExpressions() {
		Random random = new Random(1);
		for(int i = 0; i < COUNT; i++) {
			Expressions expressions = new Expressions();
			// sometimes enough for more nodes than the limit for merging wildcards
			int count = 1 + random.nextInt(random.nextInt(4) == 0 ? 60 : 8);
			for(int k = 0; k < count; k++) {
				int type = random.nextInt(10);
				if(type == 0) {
					expressions.anonymizes.add("//" + pick(random, NAMES));
				} else if(type < 4) {
					expressions.anonymizes.add(nextExpression(random, 5) + "/@" + (random.nextInt(4) == 0 ? "*" : pick(random, ATTRIBUTES)));
				} else if(type < 8) {
					expressions.anonymizes.add(nextExpression(random, 6));
				} else {
					expressions.prunes.add(nextExpression(random, 6));
				}
			}
			String[] anonymizes = expressions.anonymizes.toArray(new String[0]);
			String[] prunes = expressions.prunes.toArray(new String[0]);

			List<XmlFilter> filters = new ArrayList<>();
			filters.add(new MultiXPathXmlFilter(true, anonymizes, prunes));
			filters.add(new MultiXPathMaxNodeLengthXmlFilter(true, 100, 100, anonymizes, prunes));
			filters.add(new MultiXPathXmlIndentationFilter(true, anonymizes, prunes, INDENT));
			filters.add(new MultiXPathMaxNodeLengthXmlIndentationFilter(true, 100, 100, anonymizes, prunes, INDENT));

			assertFiltered(random, expressions, filters);
		}
	}

	@Test
	public void testSingleExpression() {
		Random random = new Random(1);
		for(int i = 0; i < COUNT; i++) {
			String expression = nextExpression(random, 4);

			Expressions anonymize = new Expressions();
			anonymize.anonymizes.add(expression);
			List<XmlFilter> filters = new ArrayList<>();
			filters.add(new SingleXPathAnonymizeXmlFilter(true, expression));
			filters.add(new SingleXPathAnonymizeMaxNodeLengthXmlFilter(true, expression, 100, 100));
			filters.add(new SingleXPathXmlIndentationFilter(true, expression, FilterType.ANON, INDENT));
			filters.add(new SingleXPathMaxNodeLengthXmlIndentationFilter(true, expression, FilterType.ANON, 100, 100, INDENT));
			assertFiltered(random, anonymize, filters);

			Expressions prune = new Expressions();
			prune.prunes.add(expression);
			filters.clear();
			filters.add(new SingleXPathPruneXmlFilter(true, expression));
			filters.add(new SingleXPathPruneMaxNodeLengthXmlFilter(true, expression, 100, 100));
			filters.add(new SingleXPathXmlIndentationFilter(true, expression, FilterType.PRUNE, INDENT));
			filters.add(new SingleXPathMaxNodeLengthXmlIndentationFilter(true, expression, FilterType.PRUNE, 100, 100, INDENT));
			assertFiltered(random, prune, filters);
		}
	}
}
