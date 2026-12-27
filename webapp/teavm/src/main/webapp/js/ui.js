/* ── TeaVM bridge ─────────────────────────────────────────────
	 Capture @JSExport globals immediately after app.js loads so no
	 later page function can shadow the names.
	 applyFilter is also captured for the synchronous fallback path.
	 Both are null if app.js did not load, see Init below. */
var _teaVMApplyFilter    = typeof applyFilter === 'function' ? applyFilter : null;
var _teaVMGetFilterClass = typeof getFilterClass === 'function' ? getFilterClass : null;
window.XmlFilterApp = {
	getFilterClass: function() { return _teaVMGetFilterClass.apply(null, arguments); }
};

/* ── Web Worker — off-main-thread filtering ───────────────── */
var _filterWorker = null;
var _workerBusy   = false;
var _pendingJob   = null; /* only the latest queued job matters */
var _debounceTimer = null;
var DEBOUNCE_MS   = 150;
/* A run which takes longer is stopped, so that a filter which never returns cannot block every later run */
var WORKER_TIMEOUT_MS = 10000;
var _workerTimer  = null;
var _activeJob    = null; /* the job which the worker is running */

/* Each run gets a number, and only the result of the latest is shown */
var _latestRun    = 0;
/* The previous output is cleared if there is no new result within this time, so it does not flicker while typing */
var STALE_OUTPUT_MS = 300;
var _staleTimer   = null;

function _startFilterWorker() {
	var worker = new Worker('js/worker.js');
	var responded = false;
	_filterWorker = worker;
	worker.onmessage = function(e) {
		if (worker !== _filterWorker) return;
		responded = true;
		var job = _activeJob;
		_workerDone();
		if (job.run === _latestRun) _applyFilterResult(e.data.result, e.data.ms, e.data.inputLen);
		_dispatchPendingJob();
	};
	worker.onerror = function(e) {
		if (worker !== _filterWorker) return;
		var job = _activeJob;
		_workerDone();
		worker.terminate();
		if (responded) {
			_startFilterWorker();
			_clearOutput();
			document.getElementById('status').textContent = 'Worker error: ' + e.message;
		} else {
			/* the worker did not load: use the synchronous fallback, also for the current job */
			_filterWorker = null;
			if (_teaVMApplyFilter && job && job.run === _latestRun) _dispatchJob(job);
		}
		_dispatchPendingJob();
	};
}

/* Number the next run, and make sure that the current output is not mistaken for its result */
function _startRun() {
	_setExportEnabled(false);
	document.getElementById('filterTiming').textContent = '';
	if (!_staleTimer) _staleTimer = setTimeout(_clearOutput, STALE_OUTPUT_MS);
	return ++_latestRun;
}

/* Drop everything which is scheduled, queued or running */
function _cancelRuns() {
	if (_debounceTimer) { clearTimeout(_debounceTimer); _debounceTimer = null; }
	_pendingJob = null;
	_latestRun++;
}

function _setExportEnabled(enabled) {
	document.getElementById('ctxOutputCopy').disabled     = !enabled;
	document.getElementById('ctxOutputDownload').disabled = !enabled;
}

function _stopStaleTimer() {
	if (_staleTimer) { clearTimeout(_staleTimer); _staleTimer = null; }
}

function _clearOutput() {
	_stopStaleTimer();
	_setExportEnabled(false);
	var out = document.getElementById('outputXml');
	out.value     = '';
	out.className = 'code-input';
	document.getElementById('filterTiming').textContent = '';
	document.getElementById('outputSizer').textContent  = '\n';
	updateOutputHighlight('', false);
	updateOutputCount(-1, -1);
}

function _workerDone() {
	_workerBusy = false;
	_activeJob = null;
	if (_workerTimer) { clearTimeout(_workerTimer); _workerTimer = null; }
}

function _dispatchPendingJob() {
	if (_pendingJob) { var job = _pendingJob; _pendingJob = null; _dispatchJob(job); }
}

try {
	_startFilterWorker();
} catch(e) {
	/* file:// origin or other restriction — worker unavailable, use sync fallback */
}

function _dispatchJob(job) {
	if (_filterWorker) {
		_workerBusy = true;
		_activeJob = job;
		_filterWorker.postMessage(job);
		_workerTimer = setTimeout(function() {
			/* the filter did not return: replace the worker, and go on with the latest input */
			_filterWorker.terminate();
			_workerDone();
			_startFilterWorker();
			_clearOutput();
			document.getElementById('status').textContent = 'Stopped: the filter did not return within ' + (WORKER_TIMEOUT_MS / 1000) + ' s.';
			_dispatchPendingJob();
		}, WORKER_TIMEOUT_MS);
		return;
	}
	/* Synchronous fallback (e.g. file:// protocol) */
	var t0 = performance.now();
	var result;
	try {
		result = _teaVMApplyFilter(
			job.input,
			job.anonymize, job.prune,
			job.maxTextNodeLength, job.maxCDATANodeLength,
			job.xmlDeclaration, job.indent
		);
	} catch(e) {
		result = 'Error: ' + e.message;
	}
	var ms = (performance.now() - t0).toFixed(2);
	if (job.run === _latestRun) _applyFilterResult(result, ms, job.inputLen);
	_dispatchPendingJob();
}

/* The document as the filter gets it: whitespace and byte order mark are not allowed in front of an XML declaration */
function _filterInput() {
	return val('inputXml').replace(/^[\s\uFEFF]+/, '');
}

/* Throws an error if a max node length is invalid */
function _collectArgs() {
	return {
		input:              _filterInput(),
		anonymize:          val('anonymize'),
		prune:              val('prune'),
		maxTextNodeLength:  intVal('maxTextNodeLength'),
		maxCDATANodeLength: intVal('maxCDATANodeLength'),
		xmlDeclaration:     boolVal('xmlDeclaration'),
		indent:             boolVal('indent') ? val('indentStyle') : '',
		inputLen:           val('inputXml').length
	};
}

function _applyFilterResult(result, ms, inputLen) {
	var out    = document.getElementById('outputXml');
	var status = document.getElementById('status');
	var timing = document.getElementById('filterTiming');

	_stopStaleTimer();
	status.textContent = '';
	out.className      = 'code-input';
	out.value = result;
	document.getElementById('outputSizer').textContent = (result || '') + '\n';
	updateOutputHighlight(result, false);

	if (result && result.startsWith('Error:')) {
		out.classList.add('error');
		updateOutputHighlight(result, true);
		status.textContent = result;
		timing.textContent = '';
		updateOutputCount(inputLen, -1);
		_setExportEnabled(false);
	} else {
		timing.textContent = ' (' + ms + ' ms)';
		updateOutputCount(inputLen, result.length);
		_setExportEnabled(true);
	}
}

/* ── Helpers ──────────────────────────────────────────────── */
function val(id)        { return document.getElementById(id).value; }
function intVal(id) {
	var el = document.getElementById(id);
	/* the value is blank if the browser cannot parse what is in the field */
	return parseMaxLength(el.validity && el.validity.badInput ? 'invalid' : el.value);
}
/* Get a max node length as a Java int, -1 (no limit) if blank. */
function parseMaxLength(text) {
	if (!text.trim()) return -1;
	var value = Number(text);
	if (!Number.isInteger(value) || value < 0 || value > 2147483647) {
		throw new Error('Max node lengths must be whole numbers from 0 to 2147483647.');
	}
	return value;
}
function boolVal(id)    { return document.getElementById(id).checked; }
function setVal(id, v)  { document.getElementById(id).value   = v; }
function setChk(id, v)  { document.getElementById(id).checked = v; }

/* ── Char counts ──────────────────────────────────────────── */
function updateInputCount() {
	var n = document.getElementById('inputXml').value.length;
	document.getElementById('inputCharCount').textContent = n.toLocaleString();
}

/* ── XML validation ───────────────────────────────────────── */
/* Returns null if the XML is well-formed, otherwise the message of the browser parser. */
function xmlError(text) {
	var doc = new DOMParser().parseFromString(text, 'application/xml');
	var error = doc.getElementsByTagName('parsererror')[0];
	if (!error) return null;
	/* Chrome and Safari have the message in a div; Firefox in the first line, with the position in the last */
	var div = error.querySelector('div');
	if (div) return div.textContent.trim().split('\n')[0];
	var lines = error.textContent.split('\n');
	var position = /Line Number \d+, Column \d+/.exec(error.textContent);
	return lines[0].replace('XML Parsing Error: ', '') + (position ? ' (' + position[0] + ')' : '');
}

var _validateTimer = null;

function _setValidationState(ok, msg) {
	var errEl   = document.getElementById('inputXmlError');
	var inputDot  = document.getElementById('inputDot');
	var outputDot = document.getElementById('outputDot');
	if (ok) {
		errEl.textContent    = '';
		inputDot.className   = 'dot dot-green';
		outputDot.className  = 'dot dot-green';
	} else {
		errEl.textContent    = '⚠ ' + msg;
		inputDot.className   = 'dot dot-red';
		outputDot.className  = 'dot dot-red';
	}
}

function validateInputXml() {
	var text  = document.getElementById('inputXml').value.trim();

	if (!text) {
		document.getElementById('inputXmlError').textContent = '';
		document.getElementById('inputDot').className  = 'dot dot-orange';
		document.getElementById('outputDot').className = 'dot dot-green';
		if (_validateTimer) { clearTimeout(_validateTimer); _validateTimer = null; }
		return;
	}

	/* Debounce: wait until typing pauses before validating */
	if (_validateTimer) clearTimeout(_validateTimer);
	_validateTimer = setTimeout(function() {
		_validateTimer = null;
		/* validate what the filter gets */
		var error = xmlError(_filterInput());
		_setValidationState(!error, error);
	}, 200);
}

function updateOutputCount(inputLen, filteredLen) {
	var el = document.getElementById('outputCharCount');
	el.className = 'char-count';
	if (filteredLen < 0) { el.textContent = '—'; return; }

	/* Base: filtered size vs input size */
	var text = filteredLen.toLocaleString();
	if (inputLen > 0 && filteredLen !== inputLen) {
		var diff = inputLen - filteredLen;
		var pct  = 100 - Math.round(Math.abs(diff) / inputLen * 100);
		if (diff > 0) {
			text += ' (' + pct + '%)';
			el.classList.add('reduced');
		} else {
			text += '  (+' + Math.abs(diff).toLocaleString() + ')';
			el.classList.add('grown');
		}
	}

	el.textContent = text;
}

/* ── Persistence (localStorage) ──────────────────────────── */
/* The other demos at skjolber.github.io share the storage, so keep the key distinct. */
var STORAGE_KEY  = 'xlf_v1';
var PERSIST_TEXT = ['anonymize', 'prune', 'maxTextNodeLength', 'maxCDATANodeLength', 'indentStyle'];
var PERSIST_BOOL = ['xmlDeclaration', 'indent', 'syntaxHighlight', 'liveFilter', 'darkMode'];

/* The input document is not stored. */
function saveSettings() {
	try {
		var s = {};
		PERSIST_TEXT.forEach(function(id) { s[id] = document.getElementById(id).value; });
		PERSIST_BOOL.forEach(function(id) { s[id] = document.getElementById(id).checked; });
		localStorage.setItem(STORAGE_KEY, JSON.stringify(s));
	} catch(e) {}
}

function loadSettings() {
	try {
		var raw = localStorage.getItem(STORAGE_KEY);
		if (!raw) return false;
		var s = JSON.parse(raw);
		PERSIST_TEXT.forEach(function(id) { if (s[id] !== undefined) document.getElementById(id).value   = s[id]; });
		PERSIST_BOOL.forEach(function(id) { if (s[id] !== undefined) document.getElementById(id).checked = s[id]; });
		return true;
	} catch(e) { return false; }
}

/* ── XML scanner ──────────────────────────────────────────── */
/* Split XML into consecutive tokens which cover all of the text, calling visit for each with
 *   kind:      punct, tag, attr, val, text, cdata, comment, pi or doctype
 *   start/end: offsets
 *   path:      local names of the element the token belongs to, and of its parents
 *   attribute: full name of the attribute, for the kinds attr and val
 * Returns false if the document is incomplete or the tags do not match; all of the text is visited also then. */
function scanXml(text, visit) {
	var i = 0, n = text.length, path = [], names = [], root = false, ok = true;

	function emit(kind, end, attribute) {
		if (end > i) visit({ kind: kind, start: i, end: end, path: path, attribute: attribute || null });
		i = end;
	}
	/* offset one past the next occurrence, or the end of the text */
	function beyond(token, from) {
		var index = text.indexOf(token, from);
		if (index === -1) { ok = false; return n; }
		return index + token.length;
	}
	function endOf(regex) {
		regex.lastIndex = i;
		return regex.test(text) ? regex.lastIndex : i;
	}
	function localName(name) { return name.slice(name.lastIndexOf(':') + 1); }
	function beyondDoctype() {
		var level = 0, j = i;
		while (j < n) {
			var c = text[j];
			if (c === '"' || c === "'") j = beyond(c, j + 1);
			else if (text.startsWith('<!--', j)) j = beyond('-->', j + 4);
			else if (text.startsWith('<?', j)) j = beyond('?>', j + 2);
			else {
				j++;
				if (c === '<') level++;
				else if (c === '>' && --level === 0) return j;
			}
		}
		ok = false;
		return n;
	}
	function pop() { path = path.slice(0, -1); names.pop(); }

	while (i < n) {
		if (text[i] !== '<') {
			var lt = text.indexOf('<', i);
			if (lt === -1) lt = n;
			if (!path.length && text.slice(i, lt).trim()) ok = false;
			emit('text', lt);
		} else if (text.startsWith('<!--', i)) {
			emit('comment', beyond('-->', i + 4));
		} else if (text.startsWith('<![CDATA[', i)) {
			if (!path.length) ok = false;
			var start = i + 9, end = beyond(']]>', start);
			var closed = text.startsWith(']]>', end - 3) && end - 3 >= start;
			emit('punct', start);
			emit('cdata', closed ? end - 3 : end);
			emit('punct', end);
		} else if (text.startsWith('<?', i)) {
			emit('pi', beyond('?>', i + 2));
		} else if (text.startsWith('<!', i)) {
			emit('doctype', beyondDoctype());
		} else {
			var closing = text[i + 1] === '/';
			var tagStart = i;
			i += closing ? 2 : 1;
			var nameEnd = endOf(/[^\s\/<>="']+/y), name = text.slice(i, nameEnd);
			i = tagStart;
			if (!name) ok = false;
			if (closing) {
				if (names[names.length - 1] !== name) ok = false;
			} else {
				if (!path.length && root) ok = false;
				root = true;
				path = path.concat(localName(name));
				names.push(name);
			}
			emit('punct', nameEnd - name.length);
			emit('tag', nameEnd);
			var empty = false, done = false;
			while (i < n && !done) {
				var c = text[i];
				if (c === '>') {
					emit('punct', i + 1);
					done = true;
				} else if (c === '<') {
					break;
				} else if (c === '/' && text[i + 1] === '>') {
					empty = true;
					emit('punct', i + 2);
					done = true;
				} else if (/[\s\/="']/.test(c)) {
					var space = endOf(/\s+/y);
					if (space === i) ok = false;
					emit('punct', Math.max(space, i + 1));
				} else {
					if (closing) ok = false;
					var attributeEnd = endOf(/[^\s\/<>="']+/y), attribute = text.slice(i, attributeEnd);
					emit('attr', attributeEnd, attribute);
					var equals = endOf(/\s*=\s*/y);
					if (equals === i) { ok = false; continue; }
					emit('punct', equals);
					var quote = text[i];
					if (quote !== '"' && quote !== "'") { ok = false; continue; }
					var valueEnd = beyond(quote, i + 1);
					var complete = valueEnd > i + 1 && text[valueEnd - 1] === quote;
					emit('punct', i + 1);
					emit('val', complete ? valueEnd - 1 : valueEnd, attribute);
					emit('punct', valueEnd);
				}
			}
			if (!done) ok = false;
			if ((closing || empty) && path.length) pop();
		}
	}
	return ok && root && !path.length;
}

/* ── Syntax highlighting ──────────────────────────────────── */
function highlightXML(text) {
	function escapeHtml(s) {
		return s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
	}
	var html = '';
	scanXml(text, function(token) {
		var value = text.slice(token.start, token.end);
		var blank = (token.kind === 'text' || token.kind === 'punct') && !value.trim();
		if (blank) { html += value; return; }
		/* the offset marks what can be right-clicked to add a filter */
		var target = /^(tag|attr|val|text|cdata)$/.test(token.kind);
		html += '<span class="x-' + token.kind + '"' +
			(target ? ' data-xml-offset="' + token.start + '"' : '') + '>' + escapeHtml(value) + '</span>';
	});
	return html;
}

function updateInputHighlight() {
	var ta  = document.getElementById('inputXml');
	var pre = document.getElementById('inputHighlight');
	var st  = ta.scrollTop, sl = ta.scrollLeft;
	pre.innerHTML = ta.value ? highlightXML(ta.value) : '';
	pre.scrollTop  = st;
	pre.scrollLeft = sl;
}

function updateOutputHighlight(text, isError) {
	var ta  = document.getElementById('outputXml');
	var pre = document.getElementById('outputHighlight');
	var st  = ta.scrollTop, sl = ta.scrollLeft;
	pre.classList.toggle('error', isError);
	if (isError || !text) {
		pre.textContent = text || '';
	} else {
		pre.innerHTML = highlightXML(text);
	}
	pre.scrollTop  = st;
	pre.scrollLeft = sl;
}

/* ── Filter implementation name ──────────────────────────── */
function updateFilterImpl() {
	var el = document.getElementById('filterImpl');
	if (!el) return;
	try {
		var args = _collectArgs();
		var name = XmlFilterApp.getFilterClass(
			args.anonymize, args.prune,
			args.maxTextNodeLength, args.maxCDATANodeLength,
			args.xmlDeclaration, args.indent
		);
		el.textContent = name || '—';
	} catch(e) { el.textContent = '—'; }
}

/* ── Builder code export ─────────────────────────────────── */
function buildFilterCode(settings, language) {
	var kotlin = language === 'kotlin';
	var terminator = kotlin ? '' : ';';
	var code = ['import com.github.skjolber.xmlfilter.XmlFilter' + terminator,
		'import com.github.skjolber.xmlfilter.core.XmlFilterBuilder' + terminator];
	if (settings.indent) code.unshift('import com.github.skjolber.indent.IndentBuilder' + terminator);
	code.push('', (kotlin ? 'val filter: XmlFilter' : 'XmlFilter filter') + ' = XmlFilterBuilder.newXmlFilter()');

	function addCall(method, args) {
		code.push('    .' + method + '(' + args.join(', ') + ')');
	}

	function stringLiteral(value) {
		var literal = JSON.stringify(value);
		if (!kotlin) return literal;
		// Keep escaped backslashes intact, spell out form feed, and escape Kotlin templates.
		return literal.replace(/\\\\|\\f|\$/g, function(token) {
			if (token === '\\f') return '\\u000c';
			return token === '$' ? '\\$' : token;
		});
	}

	// Match XmlFilterApp.buildFilter
	['anonymize', 'prune'].forEach(function(name) {
		var rules = settings[name].split(/[,\r\n]/).map(function(rule) {
			// Java String.trim() removes code units up to U+0020.
			return rule.replace(/^[\x00-\x20]+|[\x00-\x20]+$/g, '');
		}).filter(Boolean);
		if (rules.length) addCall(name, rules.map(stringLiteral));
	});

	[['maxTextNodeLength', 'maxTextNodeLength'], ['maxCDATANodeLength', 'maxCDataNodeLength']].forEach(function(limit) {
		var value = settings[limit[0]];
		if (value !== -1) addCall(limit[1], [value]); // -1 is no limit
	});

	if (settings.xmlDeclaration) addCall('keepXMLDeclaration', []);
	if (settings.indent) {
		addCall('withIdent', ['IndentBuilder().' + (settings.indent === 'tab' ? 'withTab()' : 'withSpace(' + settings.indent + ')') +
			'.withUnixLinebreak().build()'].map(function(arg) { return kotlin ? arg : 'new ' + arg; }));
	}

	code.push('    .build()' + terminator);
	return code.join('\n');
}

function setupCodeDialog() {
	var dialog = document.getElementById('codeDialog');
	var code = document.getElementById('filterCode');
	var status = document.getElementById('codeStatus');
	var copy = document.getElementById('copyCodeBtn');

	function render() {
		try {
			var language = dialog.querySelector('[name="codeLanguage"]:checked').value;
			code.value = buildFilterCode(_collectArgs(), language);
			copy.disabled = false;
			status.textContent = document.getElementById('filterImpl').textContent === '—' ?
				'Check your filter settings before using this code.' : '';
		} catch (e) {
			code.value = '';
			copy.disabled = true;
			status.textContent = e.message;
		}
	}

	document.getElementById('getCodeBtn').addEventListener('click', function() {
		render();
		dialog.showModal();
	});
	dialog.querySelector('.code-options').addEventListener('change', render);
	copy.addEventListener('click', async function() {
		try {
			await navigator.clipboard.writeText(code.value);
			status.textContent = 'Copied to clipboard.';
		} catch (e) {
			code.focus();
			code.select();
			status.textContent = 'Code selected. Use your keyboard shortcut to copy it.';
		}
	});
}

/* ── Apply filter (dispatches to worker) ─────────────────── */
function runFilter() {
	var status = document.getElementById('status');
	status.textContent = '';

	/* This invocation wins over any which is scheduled, queued or running */
	_cancelRuns();

	if (!val('inputXml').trim()) {
		if (_workerBusy) {
			_filterWorker.terminate();
			_workerDone();
			_startFilterWorker();
		}
		_clearOutput();
		return;
	}

	updateInputCount();

	var job;
	try {
		job = _collectArgs();
	} catch(e) {
		_applyFilterResult('Error: ' + e.message, '', 0);
		return;
	}
	job.run = _startRun();
	if (_workerBusy) {
		_pendingJob = job; /* replace any previously queued job */
	} else {
		_dispatchJob(job);
	}
}

/* Debounced entry point used by the live-input handler.
	 Replaces any unstarted scheduled run so only the last edit fires. */
function _scheduleLiveFilter() {
	if (_workerBusy) {
		/* Worker is running — update pending job immediately so the
			 already-running job's completion dispatches the latest input. */
		runFilter();
		return;
	}
	if (_debounceTimer) { clearTimeout(_debounceTimer); }
	_startRun();
	_debounceTimer = setTimeout(runFilter, DEBOUNCE_MS);
}

/* ── Dark mode ────────────────────────────────────────────── */
function applyTheme(dark) {
	document.documentElement.dataset.theme = dark ? 'dark' : 'light';
}

/* ── Syntax highlight toggle ──────────────────────────────── */
function setupHighlightToggle() {
	var chk   = document.getElementById('syntaxHighlight');
	var panel = document.getElementById('ioPanel');
	function apply() {
		panel.classList.toggle('no-highlight', !chk.checked);
		if (chk.checked) {
			updateInputHighlight();
			var outTa = document.getElementById('outputXml');
			updateOutputHighlight(outTa.value, outTa.classList.contains('error'));
		}
	}
	chk.addEventListener('change', apply);
	apply();
}

/* ── Live filtering & field listeners ────────────────────── */
function setupLiveFilter() {
	var liveCheckbox = document.getElementById('liveFilter');
	var applyBtn     = document.getElementById('applyBtn');

	function syncButton() {
		applyBtn.style.display = liveCheckbox.checked ? 'none' : 'block';
	}
	liveCheckbox.addEventListener('change', function() {
		syncButton();
		if (liveCheckbox.checked) runFilter();
	});

	/* Settings fields — always update impl name; run filter only when live */
	var filterFields = [
		'anonymize', 'prune', 'maxTextNodeLength', 'maxCDATANodeLength', 'xmlDeclaration', 'indent', 'indentStyle'
	];
	filterFields.forEach(function(id) {
		var el = document.getElementById(id);
		if (!el) return;
		el.addEventListener('input',  function() { updateFilterImpl(); if (liveCheckbox.checked) runFilter(); });
		el.addEventListener('change', function() { updateFilterImpl(); if (liveCheckbox.checked) runFilter(); });
	});

	/* Input XML — refresh highlight/count always; filter when live */
	var inputTa  = document.getElementById('inputXml');
	var inputPre = document.getElementById('inputHighlight');
	var cursorEl = document.getElementById('inputCursorPos');
	var errBadge = document.getElementById('inputXmlError');

	function updateCursorPos() {
		var pos   = inputTa.selectionStart;
		var text  = inputTa.value.substring(0, pos);
		var line  = text.split('\n').length;
		var col   = pos - text.lastIndexOf('\n');
		cursorEl.textContent = line + ':' + col;
	}

	function updateFloatingBadgePos() {
		var wrapperRect = inputTa.parentElement.getBoundingClientRect();
		var pad = parseFloat(getComputedStyle(document.documentElement).fontSize) * 0.35;

		/* cursor badge: sticks to top */
		var top = Math.max(pad, -wrapperRect.top + pad);
		top = Math.min(top, wrapperRect.height - cursorEl.offsetHeight - pad);
		cursorEl.style.top = top + 'px';
		var inView = wrapperRect.bottom > 0 && wrapperRect.top < window.innerHeight;
		cursorEl.classList.toggle('visible', inView);

		/* error badge: sticks to bottom */
		var viewportBottom = window.innerHeight;
		var wrapperBottom  = wrapperRect.bottom;
		var bottom = Math.max(pad, wrapperBottom - viewportBottom + pad);
		bottom = Math.min(bottom, wrapperRect.height - errBadge.offsetHeight - pad);
		errBadge.style.bottom = bottom + 'px';
	}
	window.addEventListener('scroll', updateFloatingBadgePos, { passive: true });

	inputTa.addEventListener('input', function() {
		document.getElementById('filterTiming').textContent = '';
		updateInputCount();
		updateInputHighlight();
		validateInputXml();
		updateCursorPos();
		document.getElementById('inputSizer').textContent = inputTa.value + '\n';
		if (!inputTa.value.trim()) runFilter();
		else if (liveCheckbox.checked) _scheduleLiveFilter();
	});
	inputTa.addEventListener('keyup',    updateCursorPos);
	inputTa.addEventListener('click',    updateCursorPos);
	inputTa.addEventListener('focus',    updateCursorPos);
	inputTa.addEventListener('select',   updateCursorPos);
	inputTa.addEventListener('scroll', function() {
		inputPre.scrollTop  = inputTa.scrollTop;
		inputPre.scrollLeft = inputTa.scrollLeft;
	});

	var outputTa  = document.getElementById('outputXml');
	var outputPre = document.getElementById('outputHighlight');
	outputTa.addEventListener('scroll', function() {
		outputPre.scrollTop  = outputTa.scrollTop;
		outputPre.scrollLeft = outputTa.scrollLeft;
	});

	syncButton();
	updateInputHighlight();
	document.getElementById('inputSizer').textContent = inputTa.value + '\n';
	validateInputXml();
	runFilter();
	updateFilterImpl();
}

/* ── Encodings ────────────────────────────────────────────── */
/* Decode an XML document. The encoding is from the byte order mark or the first characters, the HTTP header (if any)
 * or the XML declaration; otherwise it is UTF-8. Throws an error rather than replacing characters. */
function decodeXml(bytes, charset) {
	function startsWith() {
		return Array.prototype.every.call(arguments, function(b, i) { return bytes[i] === b; });
	}
	var detected = null;
	if (startsWith(0xEF, 0xBB, 0xBF)) detected = 'UTF-8';
	else if (startsWith(0xFF, 0xFE, 0, 0) || startsWith(0, 0, 0xFE, 0xFF)) detected = 'UTF-32';
	else if (startsWith(0xFE, 0xFF) || startsWith(0, 0x3C, 0)) detected = 'UTF-16BE';
	else if (startsWith(0xFF, 0xFE) || (startsWith(0x3C, 0) && bytes[2] !== 0)) detected = 'UTF-16LE';

	var start = String.fromCharCode.apply(null, bytes.subarray(0, 1024));
	var declared = XML_DECLARATION_ENCODING.exec(start);
	var encoding = detected || charset || (declared && declared[3]) || 'UTF-8';
	var decoder;
	try {
		decoder = new TextDecoder(encoding, { fatal: true });
	} catch(e) {
		throw new Error('The encoding ' + encoding + ' is not supported.');
	}
	try {
		if (!detected && decoder.encoding.startsWith('utf-16')) throw new Error();
		return decoder.decode(bytes);
	} catch(e) {
		throw new Error('The document is not valid ' + encoding + '.');
	}
}

var XML_DECLARATION_ENCODING = /^(\s*<\?xml\s[^>]*?\bencoding\s*=\s*)(["'])([^"'>]*)\2/;

/* Files are saved as UTF-8, so the XML declaration must not have another encoding. */
function withUtf8Declaration(text) {
	return text.replace(XML_DECLARATION_ENCODING, '$1$2UTF-8$2');
}

/* ── Per-section examples ─────────────────────────────────── */
var sectionExamples = {
	anonymize: {
		input: [
			'<?xml version="1.0" encoding="UTF-8"?>',
			'<order id="1001">',
			'  <customer ssn="123-45-6789">',
			'    <name>Alice Smith</name>',
			'    <email>alice@example.com</email>',
			'    <address>',
			'      <street>1 Main Street</street>',
			'      <city>Springfield</city>',
			'    </address>',
			'  </customer>',
			'  <login>',
			'    <user>alice</user>',
			'    <password><![CDATA[s3cr3t!]]></password>',
			'  </login>',
			'</order>'
		].join('\n'),
		anonymize: '/order/customer/@ssn\n/order/customer/email\n/order/customer/address\n//password'
	},
	prune: {
		input: [
			'<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">',
			'  <soap:Header>',
			'    <security>',
			'      <token>ZXhhbXBsZS10b2tlbg==</token>',
			'    </security>',
			'  </soap:Header>',
			'  <soap:Body>',
			'    <response>',
			'      <status>FAILED</status>',
			'      <stackTrace>NullPointerException at line 42</stackTrace>',
			'    </response>',
			'  </soap:Body>',
			'</soap:Envelope>'
		].join('\n'),
		prune: '/Envelope/Header\n//stackTrace'
	},
	limits: {
		input: [
			'<document>',
			'  <title>Short title</title>',
			'  <body>Lorem ipsum dolor sit amet, consectetur adipiscing elit. Sed do eiusmod tempor incididunt ut labore et dolore magna aliqua.</body>',
			'  <attachment><![CDATA[QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVphYmNkZWZnaGlqa2xtbm9wcXJzdHV2d3h5ejAxMjM0NTY3ODk=]]></attachment>',
			'</document>'
		].join('\n'),
		maxTextNodeLength: '40',
		maxCDATANodeLength: '20'
	},
	options: {
		input: '<?xml version="1.0" encoding="UTF-8"?><event type="login"><timestamp>2025-01-01T12:00:00Z</timestamp>' +
			'<user><id>42</id><roles><role>user</role><role>admin</role></roles></user><success/></event>',
		xmlDeclaration: true,
		indent: true
	}
};

function loadSectionExample(section) {
	var ex = sectionExamples[section];
	if (!ex) return;
	setVal('inputXml', ex.input);
	['anonymize', 'prune', 'maxTextNodeLength', 'maxCDATANodeLength'].forEach(function(id) { setVal(id, ex[id] || ''); });
	['xmlDeclaration', 'indent'].forEach(function(id) { setChk(id, !!ex[id]); });
	document.getElementById('inputSizer').textContent = ex.input + '\n';
	updateInputCount();
	updateInputHighlight();
	validateInputXml();
	updateFilterImpl();
	if (document.getElementById('liveFilter').checked) {
		runFilter();
	} else {
		_cancelRuns();
		_clearOutput();
		document.getElementById('status').textContent = '';
	}
	saveSettings();
}

/* ── Ctrl+Enter shortcut ──────────────────────────────────── */
document.addEventListener('keydown', function(e) {
	if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) runFilter();
});

/* ── Shared context-menu helpers ──────────────────────────── */
function hideAllContextMenus() {
	['inputCtxMenu', 'outputCtxMenu'].forEach(function(id) {
		var el = document.getElementById(id);
		if (el) el.classList.remove('visible');
	});
}

/* ── Input context menu (right-click) ─────────────────────── */
function setupInputContextMenu() {
	var ctxMenu     = document.getElementById('inputCtxMenu');
	var setTarget   = setupFilterMenuActions('ctxInput');
	var fileInput   = document.getElementById('fileInput');
	var urlDialog   = document.getElementById('urlDialog');
	var urlInput    = document.getElementById('urlDialogInput');
	var urlError    = document.getElementById('urlDialogError');
	var urlFetchBtn = document.getElementById('urlFetchBtn');

	function _setInputText(text) {
		var ta = document.getElementById('inputXml');
		ta.value = text;
		document.getElementById('inputSizer').textContent = text + '\n';
		updateInputCount();
		updateInputHighlight();
		validateInputXml();
		if (!text.trim() || document.getElementById('liveFilter').checked) runFilter();
		saveSettings();
	}

	function hideCtxMenu() { hideAllContextMenus(); }

	document.addEventListener('contextmenu', function(e) {
		/* skip if the click is inside the output card */
		var outputCard = document.getElementById('outputXml').closest('.card');
		if ((outputCard && outputCard.contains(e.target)) || e.target.closest('[role="menu"]')) return;
		e.preventDefault();
		hideAllContextMenus();
		setTarget(xmlTokenAtPoint('input', e.clientX, e.clientY), val('inputXml'));
		showContextMenu(ctxMenu, e.clientX, e.clientY);
	});

	document.addEventListener('click', hideCtxMenu);
	document.addEventListener('keydown', function(e) { if (e.key === 'Escape') { hideCtxMenu(); closeUrlDialog(); } });

	/* ── Security: scheme validation for URL fetch ── */

	/* Returns an error string, or null when the URL is acceptable. */
	function _validateFetchUrl(raw) {
		var parsed;
		try { parsed = new URL(raw); } catch (e) { return 'Invalid URL.'; }
		if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
			return 'Only http:// and https:// URLs are allowed.';
		}
		return null;
	}

	/* Allowed content types for URL fetch: text and XML, including types like application/soap+xml */
	var ALLOWED_CT = /^(text\/.+|application\/xml|.+\+xml)$/;

	/* ── Progress bar helpers ── */
	var urlProgress      = document.getElementById('urlProgress');
	var urlProgressBar   = document.getElementById('urlProgressBar');
	var urlProgressBytes = document.getElementById('urlProgressBytes');

	function _fmtBytes(n) {
		if (n < 1024)          return n + '\u202FB';
		if (n < 1024 * 1024)   return (n / 1024).toFixed(1) + '\u202FKB';
		return (n / (1024 * 1024)).toFixed(1) + '\u202FMB';
	}

	function _showProgress(indeterminate) {
		urlProgress.hidden = urlProgressBytes.hidden = false;
		if (indeterminate) {
			urlProgressBar.classList.add('indeterminate');
			urlProgressBar.style.width = '';
		} else {
			urlProgressBar.classList.remove('indeterminate');
			urlProgressBar.style.width = '0%';
		}
		urlProgressBytes.textContent = '';
	}

	function _updateProgress(received, total) {
		if (total) {
			urlProgressBar.style.width = Math.round(received / total * 100) + '%';
			urlProgressBytes.textContent = _fmtBytes(received) + ' / ' + _fmtBytes(total);
		} else {
			urlProgressBytes.textContent = _fmtBytes(received) + ' received';
		}
	}

	function _hideProgress() {
		urlProgress.hidden = urlProgressBytes.hidden = true;
		urlProgressBar.classList.remove('indeterminate');
		urlProgressBar.style.width = '0%';
	}

	/* Active fetch controller — null when idle */
	var _fetchController = null;

	/* ── Load from file ── */
	document.getElementById('ctxLoadFile').addEventListener('click', function() {
		hideCtxMenu();
		fileInput.value = '';
		fileInput.click();
	});

	fileInput.addEventListener('change', function() {
		var file = fileInput.files[0];
		if (!file) return;
		var reader = new FileReader();
		reader.onload  = function(ev) {
			var text;
			try {
				text = decodeXml(new Uint8Array(ev.target.result));
			} catch(e) {
				alert('Could not read the selected file: ' + e.message);
				return;
			}
			_setInputText(text);
		};
		reader.onerror = function()   { alert('Could not read the selected file.'); };
		reader.readAsArrayBuffer(file);
	});

	/* ── Load from URL ── */
	document.getElementById('ctxLoadUrl').addEventListener('click', function() {
		hideCtxMenu();
		urlInput.value           = '';
		urlError.textContent     = '';
		urlFetchBtn.disabled     = false;
		urlFetchBtn.textContent  = 'Load';
		_hideProgress();
		urlDialog.classList.add('visible');
		urlInput.focus();
	});

	function closeUrlDialog() {
		if (_fetchController) { _fetchController.abort(); _fetchController = null; }
		urlDialog.classList.remove('visible');
		urlError.textContent = '';
		_hideProgress();
	}

	document.getElementById('urlCancelBtn').addEventListener('click', closeUrlDialog);

	urlDialog.addEventListener('click', function(e) {
		if (e.target === urlDialog) closeUrlDialog();
	});

	urlInput.addEventListener('keydown', function(e) {
		if (e.key === 'Enter')  urlFetchBtn.click();
		if (e.key === 'Escape') closeUrlDialog();
	});

	urlFetchBtn.addEventListener('click', function() {
		var url = urlInput.value.trim();
		if (!url) { urlError.textContent = 'Please enter a URL.'; return; }

		var validationError = _validateFetchUrl(url);
		if (validationError) { urlError.textContent = validationError; return; }

		urlError.textContent   = '';
		urlFetchBtn.disabled   = true;
		urlFetchBtn.textContent = 'Loading\u2026';
		urlInput.disabled      = true;

		_fetchController = new AbortController();
		var signal = _fetchController.signal;

		fetch(url, { signal: signal })
			.then(function(res) {
				if (!res.ok) throw new Error('HTTP ' + res.status);
				/* Validate content-type; treat a missing header as acceptable */
				var contentType = res.headers.get('content-type') || '';
				var charset = /;\s*charset\s*=\s*"?([^\s;"]+)/i.exec(contentType);
				var ct = contentType.toLowerCase().split(';')[0].trim();
				if (ct) {
					if (!ALLOWED_CT.test(ct)) throw new Error('Unexpected content type \u201C' + ct + '\u201D');
				}
				/* Stream the body and track progress */
				var total    = parseInt(res.headers.get('content-length') || '0', 10);
				var reader   = res.body.getReader();
				var chunks   = [];
				var received = 0;
				_showProgress(!total);
				function pump() {
					return reader.read().then(function(chunk) {
						if (chunk.done) return;
						received += chunk.value.length;
						chunks.push(chunk.value);
						_updateProgress(received, total);
						return pump();
					});
				}
				return pump().then(function() {
					var buf = new Uint8Array(received), off = 0;
					for (var i = 0; i < chunks.length; i++) { buf.set(chunks[i], off); off += chunks[i].length; }
					return decodeXml(buf, charset && charset[1]);
				});
			})
			.then(function(text) {
				_fetchController = null;
				closeUrlDialog();
				_setInputText(text);
			})
			.catch(function(err) {
				_fetchController = null;
				_hideProgress();
				/* AbortError means the user cancelled — dialog already closed */
				if (err.name !== 'AbortError') {
					urlError.textContent = 'Failed: ' + err.message;
				}
			})
			.finally(function() {
				urlFetchBtn.disabled    = false;
				urlFetchBtn.textContent = 'Load';
				urlInput.disabled       = false;
			});
	});

	/* ── Clear all inputs & filters ── */
	document.getElementById('ctxClearAll').addEventListener('click', function() {
		hideCtxMenu();
		_setInputText('');
		['anonymize', 'prune', 'maxTextNodeLength', 'maxCDATANodeLength'].forEach(function(id) { setVal(id, ''); });
		['xmlDeclaration', 'indent'].forEach(function(id) { setChk(id, false); });
		updateFilterImpl();
		saveSettings();
	});
}

/* ── Filter context-menu actions ──────────────────────────── */
/* Get the expressions for an element or attribute, as in
 *   path:      absolute path, or null if there is no expression for it
 *   any:       any-depth expression, or null if there is none
 *   attribute: true if an attribute, which can be anonymized but not pruned
 *   reason:    why there is no path */
function xmlFilterTarget(path, attribute) {
	/* The scanner has removed the prefix of element names; the filter ignores prefixes of both. */
	var name = attribute ? attribute.slice(attribute.lastIndexOf(':') + 1) : null;
	var namespace = attribute === 'xmlns' || (attribute && attribute.startsWith('xmlns:'));
	var supported = path.every(isSupportedName) && (!attribute || isSupportedName(name)) && !namespace;
	var last = path[path.length - 1];
	return {
		path: supported ? '/' + path.join('/') + (attribute ? '/@' + name : '') : null,
		any: !attribute && isSupportedName(last) ? '//' + last : null,
		attribute: !!attribute,
		reason: supported ? null : namespace ? 'Namespace declarations cannot be filtered.' :
			'The path has a name which is not supported in filter expressions.'
	};
}

/* Resolve a token in the displayed XML, null if there is none or the XML is invalid. */
function xmlTargetAtOffset(text, offset) {
	var target = null;
	var valid = scanXml(text, function(token) {
		if (offset < token.start || offset >= token.end || !token.path.length) return;
		if (!/^(tag|attr|val|text|cdata)$/.test(token.kind)) return;
		if (token.kind === 'text' && !text.slice(token.start, token.end).trim()) return;
		target = xmlFilterTarget(token.path, token.attribute);
	});
	return valid ? target : null;
}

/* Use rendered token rectangles rather than elementFromPoint: the textarea
 * and other overlays can cover the text. Work with highlighting on or off,
 * and preserve the editor's selection and scroll position. */
function xmlTokenAtPoint(editor, x, y) {
	var ta = document.getElementById(editor + 'Xml');
	var pre = document.getElementById(editor + 'Highlight');
	var bounds = ta.getBoundingClientRect();
	if (ta.classList.contains('error') || x < bounds.left || x >= bounds.left + ta.clientWidth ||
		y < bounds.top || y >= bounds.top + ta.clientHeight) return null;
	var display = pre.style.display;
	try {
		pre.style.display = 'block';
		pre.scrollLeft = ta.scrollLeft;
		pre.scrollTop = ta.scrollTop;
		var tokens = pre.querySelectorAll('[data-xml-offset]');
		for (var i = 0; i < tokens.length; i++) {
			var rects = tokens[i].getClientRects();
			for (var j = 0; j < rects.length; j++) {
				var r = rects[j];
				if (r.top <= y && y < r.bottom && r.left <= x && x < r.right) {
					return xmlTargetAtOffset(ta.value, Number(tokens[i].getAttribute('data-xml-offset')));
				}
			}
		}
		return null;
	} finally {
		pre.style.display = display;
	}
}

/* Names which the expression syntax of the filter accepts, see AbstractXPathFilter */
function isSupportedName(name) {
	return name.length > 0 && !/[.@\/\[\]():|*,\s]/.test(name);
}

function addFilterRule(field, rule) {
	var rules = field.value.split(/[,\r\n]/).map(function(p) { return p.trim(); });
	if (rules.indexOf(rule) !== -1) return false;
	field.value = field.value.trimEnd() + (field.value.trim() ? '\n' : '') + rule;
	field.dispatchEvent(new Event('input', { bubbles: true }));
	return true;
}

function setupFilterMenuActions(prefix) {
	var pathActions = document.getElementById(prefix + 'PathActions');
	var filterStatus = document.getElementById(prefix + 'FilterStatus');
	var pathLabel = document.getElementById(prefix + 'Path');
	var anyLabel = document.getElementById(prefix + 'Any');
	var selectedTarget = null;
	var actions = [
		['Anonymize', 'anonymize', 'path'],
		['Prune', 'prune', 'path'],
		['AnonymizeAny', 'anonymize', 'any'],
		['PruneAny', 'prune', 'any']
	];
	actions.forEach(function(action) {
		document.getElementById(prefix + action[0]).addEventListener('click', function() {
			var rule = selectedTarget && selectedTarget[action[2]];
			if (!rule) return;
			var field = document.getElementById(action[1]);
			addFilterRule(field, rule);
			hideAllContextMenus();
			field.focus();
		});
	});
	return function(target, text) {
		/* Capture the clicked path so a pending live result cannot change it. */
		selectedTarget = target;
		filterStatus.hidden = true;
		if (!target && text.trim()) filterStatus.hidden = scanXml(text, function() {});
		pathActions.hidden = !target;
		pathLabel.textContent = target ? (target.path || target.reason) : '';
		pathLabel.title = pathLabel.textContent;
		anyLabel.textContent = target ? (target.any || (target.attribute ? 'Attributes have no any-depth filter.' :
			'No any-depth filter for this element name.')) : '';
		actions.forEach(function(action) {
			document.getElementById(prefix + action[0]).disabled = !target || !target[action[2]] ||
				(target.attribute && action[1] === 'prune');
		});
	};
}

function showContextMenu(menu, x, y) {
	menu.style.left = x + 'px';
	menu.style.top = y + 'px';
	menu.classList.add('visible');
	var r = menu.getBoundingClientRect();
	menu.style.left = Math.max(0, Math.min(x, window.innerWidth - r.width)) + 'px';
	menu.style.top = Math.max(0, Math.min(y, window.innerHeight - r.height)) + 'px';
}

function setupOutputContextMenu() {
	var outputCard = document.getElementById('outputXml').closest('.card');
	var ctxMenu = document.getElementById('outputCtxMenu');
	var setTarget = setupFilterMenuActions('ctxOutput');

	function hideCtxMenu() { hideAllContextMenus(); }

	outputCard.addEventListener('contextmenu', function(e) {
		e.preventDefault();
		e.stopPropagation();
		hideAllContextMenus();
		setTarget(xmlTokenAtPoint('output', e.clientX, e.clientY), val('outputXml'));
		showContextMenu(ctxMenu, e.clientX, e.clientY);
	});

	/* Dismiss on user scrolling, not delayed scroll events from laying out
	 * hidden highlights or focusing an editor while opening its menu. */
	['wheel', 'touchmove'].forEach(function(type) {
		document.addEventListener(type, function(e) {
			if (!e.target.closest('[role="menu"]')) hideCtxMenu();
		}, { passive: true });
	});
	window.addEventListener('resize', hideCtxMenu);

	document.getElementById('ctxOutputDownload').addEventListener('click', function() {
		hideCtxMenu();
		var text = document.getElementById('outputXml').value;
		if (!text) return;
		var blob = new Blob([withUtf8Declaration(text)], { type: 'application/xml' });
		var url  = URL.createObjectURL(blob);
		var a    = document.createElement('a');
		a.href     = url;
		a.download = 'filtered.xml';
		document.body.appendChild(a);
		a.click();
		document.body.removeChild(a);
		URL.revokeObjectURL(url);
	});

	document.getElementById('ctxOutputCopy').addEventListener('click', function() {
		hideCtxMenu();
		var text = document.getElementById('outputXml').value;
		if (!text) return;
		navigator.clipboard.writeText(text).catch(function() {
			/* Fallback for older browsers */
			var ta = document.getElementById('outputXml');
			ta.select();
			document.execCommand('copy');
		});
	});
}

/* ── XPath tooltip ────────────────────────────────────────── */
function setupXPathTooltip() {
	var tooltip = document.getElementById('xpathTooltip');
	['anonymize', 'prune'].forEach(function(id) {
		var el = document.getElementById(id);
		el.addEventListener('mouseenter', function() {
			var rect = el.getBoundingClientRect();
			tooltip.style.left = rect.left + 'px';
			tooltip.style.top  = (rect.bottom + 6) + 'px';
			tooltip.classList.add('visible');
			/* Keep within viewport */
			var tr = tooltip.getBoundingClientRect();
			if (tr.right > window.innerWidth - 8)
				tooltip.style.left = (window.innerWidth - tr.width - 8) + 'px';
			if (tr.bottom > window.innerHeight - 8)
				tooltip.style.top  = (rect.top - tr.height - 6) + 'px';
		});
		el.addEventListener('mouseleave', function() {
			tooltip.classList.remove('visible');
		});
	});
}

/* ── Path helper ──────────────────────────────────────────── */
/* Get the filter targets of all elements and attributes, or null if the XML is invalid. */
function collectXmlPaths(text) {
	var targets = new Map();
	var valid = scanXml(text, function(token) {
		if (token.kind !== 'tag' && token.kind !== 'attr') return;
		var target = xmlFilterTarget(token.path, token.attribute);
		target.label = target.path || '/' + token.path.join('/') + (token.attribute ? '/@' + token.attribute : '');
		targets.set(target.label, target);
	});
	if (!valid) return null;
	return Array.from(targets.values()).sort(function(a, b) { return a.label < b.label ? -1 : a.label > b.label ? 1 : 0; });
}

function setupPathHelper() {
	var dialog = document.getElementById('pathDialog');
	var search = document.getElementById('pathSearch');
	var list   = document.getElementById('pathList');
	var status = document.getElementById('pathStatus');
	var paths  = [];
	var MAX_SHOWN = 1000;

	function render() {
		var q = search.value.toLowerCase();
		var hits = q ? paths.filter(function(entry) { return entry.label.toLowerCase().includes(q); }) : paths;
		var shown = hits.slice(0, MAX_SHOWN);
		list.textContent = '';
		var frag = document.createDocumentFragment();
		shown.forEach(function(entry) {
			var li = document.createElement('li');
			var span = document.createElement('span');
			span.className = 'path-text';
			span.textContent = entry.label;
			var actions = document.createElement('div');
			actions.className = 'path-actions';
			[['Copy', ''], ['Anonymize', 'anonymize'], ['Prune', 'prune']].forEach(function(action) {
				var btn = document.createElement('button');
				btn.type = 'button';
				btn.className = 'header-btn';
				btn.textContent = action[0];
				btn.dataset.filterField = action[1];
				if (action[1] && !entry.path) {
					btn.disabled = true;
					btn.title = entry.reason;
				} else if (action[1] === 'prune' && entry.attribute) {
					btn.disabled = true;
					btn.title = 'Attributes can only be anonymized.';
				}
				actions.appendChild(btn);
			});
			li.appendChild(span);
			li.appendChild(actions);
			frag.appendChild(li);
		});
		list.appendChild(frag);
		status.textContent = hits.length + ' of ' + paths.length + ' paths' +
			(hits.length > shown.length ? ' (showing first ' + MAX_SHOWN + ')' : '');
	}

	function close() { dialog.classList.remove('visible'); }

	document.getElementById('pathHelperBtn').addEventListener('click', function() {
		var text = val('inputXml').trim();
		paths = text ? collectXmlPaths(text) : [];
		if (!paths) {
			paths = [];
			status.textContent = 'Input is not well-formed XML' + (xmlError(text) ? ': ' + xmlError(text) : '.');
			list.textContent = '';
			search.value = '';
			dialog.classList.add('visible');
			search.focus();
			return;
		}
		search.value = '';
		render();
		dialog.classList.add('visible');
		search.focus();
	});
	search.addEventListener('input', render);
	list.addEventListener('click', function(e) {
		var btn = e.target.closest('button');
		if (!btn) return;
		var path = btn.closest('li').querySelector('.path-text').textContent;
		var fieldId = btn.dataset.filterField;
		if (fieldId) {
			var field = document.getElementById(fieldId);
			var added = addFilterRule(field, path);
			status.textContent = added ? 'Added ' + path + ' to ' + fieldId + ' expressions.' :
				path + ' is already in ' + fieldId + ' expressions.';
			return;
		}
		var done = function() {
			btn.textContent = 'Copied';
			setTimeout(function() { btn.textContent = 'Copy'; }, 1200);
		};
		function copyFallback() {
			var ta = document.createElement('textarea');
			ta.value = path;
			document.body.appendChild(ta);
			ta.select();
			var copied = document.execCommand('copy');
			document.body.removeChild(ta);
			btn.focus();
			if (copied) done();
			else status.textContent = 'Could not copy the path to the clipboard.';
		}
		if (navigator.clipboard && navigator.clipboard.writeText) {
			navigator.clipboard.writeText(path).then(done, copyFallback);
		} else {
			copyFallback();
		}
	});
	document.getElementById('pathCloseBtn').addEventListener('click', close);
	dialog.addEventListener('click', function(e) { if (e.target === dialog) close(); });
	document.addEventListener('keydown', function(e) {
		if (e.key === 'Escape' && dialog.classList.contains('visible')) close();
	});
}

/* ── Init ─────────────────────────────────────────────────── */
(function() {
	if (typeof _teaVMGetFilterClass === 'function' && typeof _teaVMApplyFilter === 'function') {
		document.getElementById('loading').classList.add('hidden');
		loadSettings();
		applyTheme(document.getElementById('darkMode').checked);
		document.getElementById('darkMode').addEventListener('change', function() {
			applyTheme(this.checked);
		});
		setupHighlightToggle();
		setupLiveFilter();
		setupInputContextMenu();
		setupOutputContextMenu();
		setupXPathTooltip();
		setupPathHelper();
		setupCodeDialog();
		document.addEventListener('input',  saveSettings);
		document.addEventListener('change', saveSettings);
	} else {
		document.getElementById('loading').innerHTML =
			'<p style="color:#ef4444">⚠ Filter engine failed to load.<br>Check the browser console for details.</p>';
	}
})();
