const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { test } = require('node:test');
const vm = require('node:vm');
const path = require('node:path');

// Load the pure UI helpers without starting the browser application.
const source = readFileSync(path.join(__dirname, '../../main/webapp/js/ui.js'), 'utf8');
const context = vm.createContext({});
for (const name of ['scanXml', 'highlightXML', 'isSupportedName', 'xmlFilterTarget', 'xmlTargetAtOffset', 'collectXmlPaths', 'buildFilterCode']) {
	const start = source.indexOf('function ' + name + '(');
	vm.runInContext(source.slice(start, source.indexOf('\n}', start) + 2), context);
}
const { scanXml, highlightXML, xmlTargetAtOffset, collectXmlPaths, buildFilterCode } = context;

function scan(xml) {
	const tokens = [];
	const valid = scanXml(xml, token => tokens.push(token));
	return { valid, tokens, text: tokens.map(token => xml.slice(token.start, token.end)).join('') };
}

const DOCUMENT = '<?xml version="1.0"?>\n<!DOCTYPE a [<!ENTITY e "a>b"> <!-- > \' --> ]>\n' +
	'<n:a xmlns:n="urn:x" id="1">\n\t<b k = \'x>y\' n:m="2">te&amp;xt</b ><!-- <x> --><c/><d><![CDATA[<z>]]></d><b>last</b>\n</n:a>\n';

test('the tokens cover all of the text, also when it is incomplete', () => {
	assert.equal(scan(DOCUMENT).valid, true);
	for (let i = 0; i <= DOCUMENT.length; i++) {
		const { text } = scan(DOCUMENT.slice(0, i));
		assert.equal(text, DOCUMENT.slice(0, i));
	}
	for (const xml of ['<', '</', '<a', '<a b', '<a b=', '<a b="', '<a "">', '< a>', '<a / b>', '<![CDATA[', '<!', '<a =>', '</a b="c">']) {
		const { valid, text } = scan(xml);
		assert.equal(text, xml);
		assert.equal(valid, false, xml);
	}
});

test('documents where the tags do not match are invalid', () => {
	for (const xml of ['', 'text', '<a><b></a>', '<a></b>', '<a/><b/>', '<a/>text', '<n:a></a>', '</a>']) {
		assert.equal(scan(xml).valid, false, xml);
	}
});

test('elements, attributes and their values resolve to their path, without namespace prefixes', () => {
	const target = (token, last) => xmlTargetAtOffset(DOCUMENT, last ? DOCUMENT.lastIndexOf(token) : DOCUMENT.indexOf(token));
	assert.equal(target('n:a').path, '/a');
	assert.equal(target('n:a>').path, '/a');
	assert.equal(target('te&amp;xt').path, '/a/b');
	assert.equal(target('te&amp;xt').any, '//b');
	assert.equal(target('last').path, '/a/b');
	assert.equal(target('c/>').path, '/a/c');
	assert.equal(target('<z>').path, '/a/d');
	assert.equal(target('id=').path, '/a/@id');
	assert.equal(target('x>y').path, '/a/b/@k');
	assert.equal(target('n:m').path, '/a/b/@m');
	assert.equal(target('n:m').any, null);
	assert.equal(target('n:m').attribute, true);
	assert.equal(target('xmlns:n').path, null);
});

test('comments, declarations, punctuation, whitespace and invalid documents do not offer filters', () => {
	for (const token of ['<?xml', '<!DOCTYPE', '<!-- <x>', '<n:a', '\n\t<b', '\t<b']) {
		assert.equal(xmlTargetAtOffset(DOCUMENT, DOCUMENT.indexOf(token)), null, token);
	}
	assert.equal(xmlTargetAtOffset('<a><b>text</b>', 7), null);
});

test('names which expressions do not support never become broader or invalid filters', () => {
	const xml = '<a><b.c>1</b.c><d.e><f>2</f></d.e><g h.i="3"/></a>';
	assert.equal(xmlTargetAtOffset(xml, xml.indexOf('1')).path, null);
	assert.equal(xmlTargetAtOffset(xml, xml.indexOf('1')).any, null);
	assert.equal(xmlTargetAtOffset(xml, xml.indexOf('2')).path, null);
	assert.equal(xmlTargetAtOffset(xml, xml.indexOf('2')).any, '//f');
	assert.equal(xmlTargetAtOffset(xml, xml.indexOf('3')).path, null);
});

test('the path helper lists each path once', () => {
	assert.deepEqual(Array.from(collectXmlPaths('<a x="1"><b/><b y="2"/><c.d/></a>'), t => [t.label, t.path]), [
		['/a', '/a'], ['/a/@x', '/a/@x'], ['/a/b', '/a/b'], ['/a/b/@y', '/a/b/@y'], ['/a/c.d', null]
	]);
	assert.equal(collectXmlPaths('<a>'), null);
});

test('highlighting escapes the document and marks what can be filtered', () => {
	const html = highlightXML('<a b="<&quot;">x<!-- <script> --></a>');
	assert.ok(!html.includes('<script>'));
	assert.ok(html.includes('data-xml-offset="1">a</span>'));
	assert.equal(html.replace(/<[^>]+>/g, '').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&'),
		'<a b="<&quot;">x<!-- <script> --></a>');
});

test('the exported code has the configured options only', () => {
	const settings = { anonymize: ' /a/b ,\n//c$d', prune: '', maxTextNodeLength: -1, maxCDATANodeLength: 0, xmlDeclaration: true, indent: '4' };
	assert.equal(buildFilterCode(settings, 'java'), [
		'import com.github.skjolber.indent.IndentBuilder;',
		'import com.github.skjolber.xmlfilter.XmlFilter;',
		'import com.github.skjolber.xmlfilter.core.XmlFilterBuilder;',
		'',
		'XmlFilter filter = XmlFilterBuilder.newXmlFilter()',
		'    .anonymize("/a/b", "//c$d")',
		'    .maxCDataNodeLength(0)',
		'    .keepXMLDeclaration()',
		'    .withIdent(new IndentBuilder().withSpace(4).withUnixLinebreak().build())',
		'    .build();'
	].join('\n'));
	const kotlin = buildFilterCode({ ...settings, indent: 'tab' }, 'kotlin');
	assert.match(kotlin, /val filter: XmlFilter = /);
	assert.match(kotlin, /"\/\/c\\\$d"/);
	assert.match(kotlin, /\.withIdent\(IndentBuilder\(\)\.withTab\(\)/);
	assert.doesNotMatch(buildFilterCode({ ...settings, indent: '' }, 'java'), /ndent/);
	assert.throws(() => buildFilterCode({ ...settings, maxTextNodeLength: -2 }, 'java'), /cannot be negative/);
	assert.throws(() => buildFilterCode({ ...settings, maxTextNodeLength: 2 ** 31 }, 'java'), /Java int/);
});
