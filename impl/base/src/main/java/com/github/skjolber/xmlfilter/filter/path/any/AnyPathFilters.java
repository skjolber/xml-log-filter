package com.github.skjolber.xmlfilter.filter.path.any;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter;
import com.github.skjolber.xmlfilter.filter.AbstractXPathFilter.FilterType;

public class AnyPathFilters {

	public static AnyPathFilters create(AnyPathFilter ... any) {
		return create(Arrays.asList(any));
	}

	public static AnyPathFilters create(List<AnyPathFilter> any) {
		// if the same name is both pruned and anonymized, prune takes precedence
		Map<String, FilterType> names = new LinkedHashMap<>();
		int maxLength = 0;
		for(AnyPathFilter filter : any) {
			names.merge(filter.pathString, filter.filterType, FilterType::strongest);
			maxLength = Math.max(maxLength, filter.pathChars.length);
		}
		
		// index by length and first character
		int[][] counts = new int[maxLength + 1][];
		for(String name : names.keySet()) {
			int length = name.length();
			if(counts[length] == null) {
				counts[length] = new int[256];
			}
			counts[length][name.charAt(0) & 0xFF]++;
		}
		
		AnyPathFilter[][][] filters = new AnyPathFilter[maxLength + 1][][];
		for(Map.Entry<String, FilterType> entry : names.entrySet()) {
			AnyPathFilter filter = new AnyPathFilter(entry.getKey(), entry.getValue());
			
			int length = filter.pathChars.length;
			int first = filter.pathChars[0] & 0xFF;
			if(filters[length] == null) {
				filters[length] = new AnyPathFilter[256][];
			}
			if(filters[length][first] == null) {
				filters[length][first] = new AnyPathFilter[counts[length][first]];
			}
			filters[length][first][--counts[length][first]] = filter;
		}
		return new AnyPathFilters(filters, names);
	}

	/** Exact-match lookup: {@code [length][first character & 0xFF]}. */
	private final AnyPathFilter[][][] filters;
	private final Map<String, FilterType> names;

	private AnyPathFilters(AnyPathFilter[][][] filters, Map<String, FilterType> names) {
		this.filters = filters;
		this.names = names;
	}

	public FilterType matchPath(String localName) {
		return names.get(localName);
	}
	
	public FilterType matchPath(final char[] chars, int start, int end) {
		int length = end - start;
		if(length <= 0 || length >= filters.length) {
			return null;
		}
		AnyPathFilter[][] lengthBucket = filters[length];
		if(lengthBucket != null) {
			AnyPathFilter[] candidates = lengthBucket[chars[start] & 0xFF];
			if(candidates != null) {
				for(AnyPathFilter candidate : candidates) {
					if(AbstractXPathFilter.matchXPath(chars, start, end, candidate.pathChars)) {
						return candidate.filterType;
					}
				}
			}
		}
		return null;
	}

}
