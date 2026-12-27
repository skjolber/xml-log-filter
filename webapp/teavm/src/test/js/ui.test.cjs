const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { test } = require('node:test');
const vm = require('node:vm');
const path = require('node:path');

// Load the pure UI helpers without starting the browser application.
const source = readFileSync(path.join(__dirname, '../../main/webapp/js/ui.js'), 'utf8');
const context = vm.createContext({ TextDecoder });
vm.runInContext(/^var XML_DECLARATION_ENCODING = .*$/m.exec(source)[0], context);
for (const name of ['scanXml', 'highlightXML', 'isSupportedName', 'xmlFilterTarget', 'xmlTargetAtOffset', 'collectXmlPaths', 'buildFilterCode', 'parseMaxLength', 'decodeXml', 'withUtf8Declaration']) {
	const start = source.indexOf('function ' + name + '(');
	vm.runInContext(source.slice(start, source.indexOf('\n}', start) + 2), context);
}
const { scanXml, highlightXML, xmlTargetAtOffset, collectXmlPaths, buildFilterCode, parseMaxLength, decodeXml, withUtf8Declaration } = context;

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
});

test('max node lengths are read as a whole, and must fit in a Java int', () => {
	for (const [text, value] of [['', -1], [' ', -1], ['0', 0], ['100', 100], ['1e2', 100], ['5.0', 5], ['2147483647', 2147483647]]) {
		assert.equal(parseMaxLength(text), value, text);
	}
	for (const text of ['-1', '1.5', '2147483648', '1e10', '12abc', 'invalid']) {
		assert.throws(() => parseMaxLength(text), /whole numbers from 0 to 2147483647/, text);
	}
});

test('documents are decoded using their own encoding', () => {
	const xml = encoding => '<?xml version="1.0" encoding="' + encoding + '"?><a>caf\u00e9</a>';
	const bytes = (text, encoding, bom = []) => new Uint8Array([...bom, ...Buffer.from(text, encoding)]);
	const swap = array => new Uint8Array(Buffer.from(array).swap16());

	assert.equal(decodeXml(bytes('<a>caf\u00e9</a>', 'utf8')), '<a>caf\u00e9</a>');
	assert.equal(decodeXml(bytes(xml('UTF-8'), 'utf8', [0xEF, 0xBB, 0xBF])), xml('UTF-8'));
	assert.equal(decodeXml(bytes(xml('ISO-8859-1'), 'latin1')), xml('ISO-8859-1'));
	assert.equal(decodeXml(bytes(xml('UTF-16'), 'utf16le', [0xFF, 0xFE])), xml('UTF-16'));
	assert.equal(decodeXml(swap(bytes(xml('UTF-16'), 'utf16le', [0xFF, 0xFE]))), xml('UTF-16'));
	assert.equal(decodeXml(bytes(xml('UTF-16LE'), 'utf16le')), xml('UTF-16LE'));
	assert.equal(decodeXml(swap(bytes(xml('UTF-16BE'), 'utf16le'))), xml('UTF-16BE'));
	// the HTTP header is used before the declaration
	assert.equal(decodeXml(bytes(xml('UTF-8'), 'latin1'), 'iso-8859-1'), xml('UTF-8'));
	assert.equal(decodeXml(new Uint8Array()), '');

	assert.throws(() => decodeXml(bytes(xml('UTF-8'), 'latin1')), /not valid UTF-8/);
	assert.throws(() => decodeXml(bytes(xml('UTF-16'), 'utf8')), /not valid UTF-16/);
	assert.throws(() => decodeXml(bytes(xml('IBM037'), 'latin1')), /IBM037 is not supported/);
	assert.throws(() => decodeXml(new Uint8Array([0xFF, 0xFE, 0, 0, 0x3C, 0, 0, 0])), /UTF-32 is not supported/);
});

test('the declaration of a download agrees with its bytes', () => {
	assert.equal(withUtf8Declaration('<?xml version="1.0" encoding="ISO-8859-1"?><a>\u00e9</a>'), '<?xml version="1.0" encoding="UTF-8"?><a>\u00e9</a>');
	assert.equal(withUtf8Declaration("<?xml version='1.0' encoding = 'UTF-16' standalone='yes'?><a/>"), "<?xml version='1.0' encoding = 'UTF-8' standalone='yes'?><a/>");
	for (const xml of ['<?xml version="1.0"?><a encoding="x"/>', '<a encoding="x"/>', '<?xml version="1.0"?><b><?xml encoding="x"?></b>']) {
		assert.equal(withUtf8Declaration(xml), xml);
	}
});
