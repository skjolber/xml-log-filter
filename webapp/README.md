# webapp — XML Log Filter demo
Interactive demo of the filters, running in the browser. The Java library is compiled to JavaScript using [TeaVM](https://teavm.org/), and the result is a static site on GitHub Pages:

<https://skjolber.github.io/xml-log-filter/>

The page is based on the demo of [json-log-filter](https://github.com/skjolber/json-log-filter/tree/main/webapp).

## Layout

```
webapp/teavm/
├── pom.xml
└── src/
    ├── main/java/…/web/XmlFilterApp.java   entry point, methods exported using @JSExport
    ├── main/webapp/index.html              the page
    ├── main/webapp/js/ui.js                user interface
    ├── main/webapp/js/worker.js            runs the filter off the main thread
    └── test/js/                            tests, for Node.js
```

TeaVM compiles bytecode, so the module has ordinary dependencies on the `api`, `base` and `core` artifacts. The exported methods become global functions in `app.js`, which both the page and the worker load.

The option `strict` of the TeaVM plugin must stay on: the filters rely on array bounds checks to detect incomplete documents.

## Features
 * Anonymize and prune using XPath expressions
 * Max text and CDATA node lengths
 * Keep the XML declaration, indent
 * Shows the filter implementation in use, and Java or Kotlin code for the current settings
 * Right-click an element, attribute or value in the input or output to add a filter for it
 * Path helper: search all paths in the input

The indenting filters keep existing whitespace, so indent is for input without indentation.

## Building
From the root of the project, using Java 17 or later:

```bash
mvn clean package -P webapp -pl webapp/teavm -am -DskipTests -Dmaven.javadoc.skip=true
node --test webapp/teavm/src/test/js/*.cjs
```

The site is then at `webapp/teavm/target/webapp`. The worker needs a web server:

```bash
python3 -m http.server 8080 -d webapp/teavm/target/webapp
```

## Deployment
`.github/workflows/pages.yml` builds and deploys the site when the filters or the demo change on `master`, or when started manually.

This requires that the source is set to **GitHub Actions** under **Settings → Pages** for the repository.

The module is not published to Maven Central.
