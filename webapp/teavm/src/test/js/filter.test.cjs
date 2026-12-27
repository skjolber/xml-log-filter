const assert = require('node:assert/strict');
const { existsSync, readFileSync } = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const vm = require('node:vm');

const scripts = path.join(__dirname, '../../main/webapp/js');
// Build the TeaVM bundle with mvn package -P webapp -pl webapp/teavm -am
const bundle = path.join(__dirname, '../../../target/teavm-js/app.js');
const needsBundle = { skip: !existsSync(bundle) && 'build the TeaVM bundle first' };

class FakeWorker {
	postMessage(job) { this.job = job; }
	terminate() { this.terminated = true; }
	respond(result) { this.onmessage({ data: { result, ms: '1.00', inputLen: this.job.inputLen } }); }
}

// Timers which run when told to
function timers() {
	const pending = new Map();
	let id = 0;
	return {
		setTimeout(callback, delay) { pending.set(++id, { callback, delay }); return id; },
		clearTimeout(timer) { pending.delete(timer); },
		run(delay) {
			for (const [timer, entry] of [...pending]) {
				if (entry.delay === delay && pending.delete(timer)) entry.callback();
			}
		}
	};
}

function page(overrides = {}, init = false) {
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
	vm.runInContext(init ? source : source.split('/* ── Init ')[0], context);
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
	const { context, getElementById } = page({ Worker: FakeWorker });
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

test('only the result of the latest run is shown, and can be exported', () => {
	const clock = timers();
	const { context, getElementById } = page({ Worker: FakeWorker, setTimeout: clock.setTimeout, clearTimeout: clock.clearTimeout });
	const output = getElementById('outputXml');
	const exportable = () => !getElementById('ctxOutputCopy').disabled && !getElementById('ctxOutputDownload').disabled;
	const document = '<user><password>sample</password></user>';

	getElementById('inputXml').value = document;
	context.runFilter();
	const worker = context._filterWorker;
	assert.equal(exportable(), false);

	// superseded while running
	getElementById('anonymize').value = '//password';
	context.runFilter();
	worker.respond(document);
	assert.equal(output.value, '');
	assert.equal(exportable(), false);
	assert.equal(worker.job.anonymize, '//password');

	// the second run does not return
	clock.run(context.WORKER_TIMEOUT_MS);
	assert.equal(worker.terminated, true);
	assert.equal(output.value, '');
	assert.equal(exportable(), false);
	assert.match(getElementById('status').textContent, /did not return/);

	context.runFilter();
	context._filterWorker.respond('<filtered/>');
	assert.equal(output.value, '<filtered/>');
	assert.equal(exportable(), true);

	// the previous output is not left for long, nor available for export
	context.runFilter();
	assert.equal(exportable(), false);
	clock.run(context.STALE_OUTPUT_MS);
	assert.equal(output.value, '');
	context._filterWorker.respond('Error: failed');
	assert.equal(exportable(), false);

	// a live edit makes the output outdated before the run starts
	context._filterWorker.job = null;
	context._scheduleLiveFilter();
	assert.equal(context._filterWorker.job, null);
	assert.equal(exportable(), false);
	clock.run(context.DEBOUNCE_MS);
	context._filterWorker.respond('<live/>');
	assert.equal(output.value, '<live/>');
	assert.equal(exportable(), true);
});

test('loading an example without live filtering discards late results', () => {
	const clock = timers();
	const { context, getElementById } = page({
		Worker: FakeWorker, setTimeout: clock.setTimeout, clearTimeout: clock.clearTimeout, DOMParser: class {}
	});
	getElementById('inputXml').value = '<a/>';
	context.runFilter();
	getElementById('liveFilter').checked = false;
	context.loadSectionExample('prune');
	context._filterWorker.respond('<a/>');
	assert.equal(getElementById('outputXml').value, '');
	assert.equal(getElementById('ctxOutputCopy').disabled, true);
});

test('invalid max node lengths are an error, also for the output of an earlier run', () => {
	const { context, getElementById } = page({ applyFilter: (xml, a, p, maxText) => xml + maxText });
	getElementById('inputXml').value = '<a/>';
	getElementById('maxTextNodeLength').value = '1e2';
	context.runFilter();
	assert.equal(getElementById('outputXml').value, '<a/>100');
	getElementById('maxTextNodeLength').value = '2147483648';
	context.runFilter();
	assert.match(getElementById('outputXml').value, /^Error: Max node lengths/);
	assert.equal(getElementById('ctxOutputDownload').disabled, true);
	// what the browser cannot parse
	getElementById('maxTextNodeLength').value = '';
	getElementById('maxTextNodeLength').validity = { badInput: true };
	context.runFilter();
	assert.match(getElementById('outputXml').value, /^Error: Max node lengths/);
});

test('a worker which does not load is replaced by the main bundle', () => {
	const { context, getElementById } = page({ Worker: FakeWorker, applyFilter: () => '<sync/>' });
	getElementById('inputXml').value = '<a/>';
	context.runFilter();
	context._filterWorker.onerror({});
	assert.equal(context._filterWorker, null);
	assert.equal(getElementById('outputXml').value, '<sync/>');
	context.runFilter();
	assert.equal(getElementById('outputXml').value, '<sync/>');
});

test('there is a message if the main bundle does not load', () => {
	const { getElementById } = page({ applyFilter: undefined, getFilterClass: undefined }, true);
	assert.match(getElementById('loading').innerHTML, /failed to load/);
	const source = readFileSync(path.join(scripts, 'ui.js'), 'utf8');
	const elements = {};
	vm.runInNewContext(source, { window: {}, document: { getElementById: id => elements[id] ||= {}, addEventListener() {} } });
	assert.match(elements.loading.innerHTML, /failed to load/);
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

test('the declaration is first in the document, also with indentation', needsBundle, () => {
	const { applyFilter } = engine();
	assert.equal(applyFilter('<?xml version="1.0"?><a><b>1</b></a>', '', '', -1, -1, true, '2'), '<?xml version="1.0"?>\n<a>\n  <b>1</b>\n</a>');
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
