/* Web Worker — runs the TeaVM-compiled filter off the main thread */
importScripts('./app.js');

self.onmessage = function(e) {
	var d = e.data;
	var t0 = performance.now();
	var result;
	try {
		result = applyFilter(
			d.input,
			d.anonymize, d.prune,
			d.maxTextNodeLength, d.maxCDATANodeLength,
			d.xmlDeclaration, d.indent
		);
	} catch(e) {
		result = 'Error: ' + e.message;
	}
	var ms = (performance.now() - t0).toFixed(2);
	self.postMessage({ result: result, ms: ms, inputLen: d.inputLen });
};
