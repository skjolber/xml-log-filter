const assert = require('node:assert/strict');
const { existsSync, readFileSync } = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const vm = require('node:vm');

const scripts = path.join(__dirname, '../../main/webapp/js');
// Build the TeaVM bundle with mvn package -P webapp -pl webapp/teavm -am
const bundle = path.join(__dirname, '../../../target/teavm-js/app.js');
const needsBundle = { skip: !existsSync(bundle) && 'build the TeaVM bundle first' };

function page(overrides = {}) {
	const elements = {};
	function getElementById(id) {
		return elements[id] ||= {
			value: '', checked: false, classList: { add() {}, remove() {}, toggle() {} }
		};
	}
	const context = vm.createContext({
		window: {}, document: { getElementById, addEventListener() {} },
		localStorage: {
			getItem(key) { return this[key]; },
			setItem(key, value) { this[key] = value; }
		},
		getFilterClass() {}, applyFilter() {},
		performance, setTimeout, clearTimeout, ...overrides
	});
	const source = readFileSync(path.join(scripts, 'ui.js'), 'utf8');
	vm.runInContext(source.split('/* ── Init ')[0], context);
	return { context, getElementById };
}

function engine() {
	const context = vm.createContext({ performance });
	vm.runInContext(readFileSync(bundle, 'utf8'), context);
	return context;
}

test('the document is not stored with the settings', () => {
	const { context, getElementById } = page();
	getElementById('inputXml').value = '<secret/>';
	getElementById('anonymize').value = '//a';
	context.saveSettings();
	const stored = context.localStorage.xlf_v1;
	assert.ok(!stored.includes('secret'));
	getElementById('anonymize').value = '';
	assert.equal(context.loadSettings(), true);
	assert.equal(getElementById('anonymize').value, '//a');
});

test('clear discards queued work and ignores late results from the old worker', () => {
	class Worker {
		postMessage(job) { this.job = job; }
		terminate() { this.terminated = true; }
	}
	const { context, getElementById } = page({ Worker });
	const old = context._filterWorker;
	const input = getElementById('inputXml');
	input.value = '\uFEFF\n<a/>';
	context.runFilter();
	assert.equal(old.job.input, '<a/>');
	input.value = '<b/>';
	context.runFilter();
	input.value = '';
	context.runFilter();
	assert.equal(old.terminated, true);
	assert.equal(context._pendingJob, null);
	old.onmessage({ data: { result: old.job.input } });
	assert.equal(getElementById('outputXml').value, '');
	input.value = '<c/>';
	context.runFilter();
	context._filterWorker.onmessage({ data: { result: '<c/>', inputLen: 4 } });
	assert.equal(getElementById('outputXml').value, '<c/>');
	clearTimeout(context._workerTimer);
});

test('the page and the worker filter the same way', needsBundle, () => {
	const context = engine();
	const { context: ui, getElementById } = page(context);
	getElementById('inputXml').value = '\uFEFF<?xml version="1.0"?><a x="1"><b>secret</b><c><d/></c><e>abcdefgh</e></a>';
	getElementById('anonymize').value = '/a/@x\n//b';
	getElementById('prune').value = '/a/c';
	getElementById('maxTextNodeLength').value = '3';
	ui.runFilter();
	const expected = '<a x="[*****]"><b>[*****]</b><c><!-- [SUBTREE REMOVED] --></c><e>abc...[TRUNCATED BY 5]</e></a>';
	assert.equal(getElementById('outputXml').value, expected);

	let response;
	context.importScripts = () => {};
	context.self = { postMessage(data) { response = data; } };
	vm.runInContext(readFileSync(path.join(scripts, 'worker.js'), 'utf8'), context);
	context.self.onmessage({ data: ui._collectArgs() });
	assert.equal(response.result, expected);
});

test('indentation has line breaks', needsBundle, () => {
	const { applyFilter, getFilterClass } = engine();
	const xml = '<a><b>1</b></a>';
	assert.equal(applyFilter(xml, '', '', -1, -1, false, '2').trim(), '<a>\n  <b>1</b>\n</a>');
	assert.equal(applyFilter(xml, '', '', -1, -1, false, 'tab').trim(), '<a>\n\t<b>1</b>\n</a>');
	assert.equal(applyFilter(xml, '', '', -1, -1, false, ''), xml);
	assert.equal(getFilterClass('', '', -1, -1, false, '2'), 'XmlIndentationFilter');
});

test('invalid settings and incomplete documents give an error', needsBundle, () => {
	const { applyFilter, getFilterClass } = engine();
	assert.match(applyFilter('<a/>', 'a.b', '', -1, -1, false, ''), /^Error: Illegal expression 'a\.b'/);
	assert.match(applyFilter('<a/>', '', '/a/@b', -1, -1, false, ''), /^Error: Illegal expression/);
	assert.match(applyFilter('<a/>', '', '', -2, -1, false, ''), /^Error: Max node lengths/);
	assert.equal(getFilterClass('a.b', '', -1, -1, false, ''), '');
	const xml = '<a x="1"><b>secret</b><c><![CDATA[x]]></c></a>';
	for (const indent of ['', '2']) {
		for (let i = xml.indexOf('<b>'); i < xml.length - 3; i++) {
			assert.match(applyFilter(xml.slice(0, i), '//b\n/a/@x', '/a/c', 1, 1, false, indent), /^Error: /, xml.slice(0, i));
		}
	}
});
