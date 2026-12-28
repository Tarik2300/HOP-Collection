// Run from the repository root: node --test src/test/js/edition-check.test.cjs
const assert = require("node:assert/strict");
const test = require("node:test");
const fs = require("node:fs");
const vm = require("node:vm");
const path = require("node:path");

const common = fs.readFileSync(path.join(__dirname, "../../main/resources/static/js/common.js"), "utf8");
const source = fs.readFileSync(path.join(__dirname, "../../main/resources/static/js/search.js"), "utf8");

function element() {
    return {
        children: [], dataset: {}, textContent: "", value: "", hidden: false, disabled: false,
        append(...children) { this.children.push(...children); },
        appendChild(child) { this.children.push(child); },
        replaceChildren(...children) { this.children = children; this.textContent = ""; },
        setAttribute(name, value) { this[name] = value; },
        addEventListener(event, callback) { this[event] = callback; },
        querySelector() { return element(); }
    };
}

function fixture() {
    const calls = [];
    const responses = [];
    const context = vm.createContext({
        URLSearchParams,
        document: {getElementById: element, createElement: element},
        fetch: async (url, options) => {
            calls.push({url, options});
            if (!responses.length) throw new Error("Unexpected fetch");
            return responses.shift();
        }
    });
    vm.runInContext(common, context);
    vm.runInContext(source, context);
    const book = {title: "Dune", authors: ["Frank Herbert"],
        edition: {title: "Dune paperback", isbns: ["9780441172719"],
            publishers: ["Ace"], publishDate: "1990"}};
    const panel = context.createEditionCheck(book);
    const form = panel.children[1];
    const [fields, result] = form.children;
    const [title, type, isbn, authors, edition] = fields.children.map(label => label.children[0]);
    const submit = () => form.submit({preventDefault() {}});
    const reply = (status, data) => ({status, ok: status >= 200 && status < 300, json: async () => data});
    const queue = (status, data) => responses.push(
        reply(200, {headerName: "X-CSRF-TOKEN", token: "test-token"}), reply(status, data));
    const queueCsrfFailure = () => responses.push(reply(403, {}));
    return {calls, fields, result, title, type, isbn, authors, edition, form, submit, queue, queueCsrfFailure};
}

const item = {id: 42, title:"Dune", type:"BOOK", authors:"Frank Herbert", isbnEan:"0441172717", edition:"Paperback"};

test("prefills suggested edition and asks for type before checking", async () => {
    const f = fixture();
    assert.equal(f.title.value, "Dune paperback");
    assert.equal(f.isbn.value, "9780441172719");
    assert.equal(f.edition.value, "Ace, 1990");
    await f.submit();
    assert.equal(f.result.dataset.state, "insufficient");
    assert.equal(f.calls.length, 0);
});

test("code match uses owner-scoped endpoint, CSRF and confirmed metadata", async () => {
    const f = fixture();
    f.title.value = "Dune";
    f.type.value = "BOOK";
    f.queue(200, [{item, codeMatch:true, titleTypeMatch:true}]);
    await f.submit();
    assert.equal(f.result.dataset.state, "code");
    assert.match(f.result.children[0].children[0].textContent, /0441172717.*Paperback/);
    assert.deepEqual(f.calls.map(c => c.url), ["/api/collection/csrf", "/api/collection/duplicates"]);
    const request = f.calls[1].options;
    assert.equal(request.method, "POST");
    assert.equal(request.headers["X-CSRF-TOKEN"], "test-token");
    assert.deepEqual(JSON.parse(request.body), {
        title:"Dune", type:"BOOK", isbnEan:"9780441172719", authors:"Frank Herbert",
        edition:"Ace, 1990", seriesName:null, seriesNumber:null
    });
    assert.equal(f.fields.disabled, false);
});

test("title and type match without ISBN is only a possible duplicate", async () => {
    const f = fixture();
    f.type.value = "COMIC";
    f.isbn.value = "";
    f.queue(200, [{item:{...item, type:"COMIC", isbnEan:null}, codeMatch:false, titleTypeMatch:true}]);
    await f.submit();
    assert.equal(f.result.dataset.state, "possible");
    assert.equal(JSON.parse(f.calls[1].options.body).isbnEan, null);
    assert.match(f.result.textContent, /Possible duplicate/);
    f.form.input();
    assert.equal(f.result.hidden, true);
});

test("no match is qualified, not a promise of ownership", async () => {
    const f = fixture();
    f.type.value = "BOOK";
    f.queue(200, []);
    await f.submit();
    assert.equal(f.result.dataset.state, "clear");
    assert.match(f.result.textContent, /information provided/);
});

test("invalid ISBN is shown as insufficient information", async () => {
    const f = fixture();
    f.type.value = "BOOK";
    f.isbn.value = "invalid";
    f.queue(400, {});
    await f.submit();
    assert.equal(f.result.dataset.state, "insufficient");
    assert.equal(f.fields.disabled, false);
});

test("server failure never looks like a clear result", async () => {
    const f = fixture();
    f.type.value = "BOOK";
    f.queue(500, {});
    await f.submit();
    assert.equal(f.result.dataset.state, "error");
    assert.equal(f.fields.disabled, false);
});

test("malformed response and blank title do not show no match", async () => {
    const f = fixture();
    f.type.value = "BOOK";
    f.queue(200, {});
    await f.submit();
    assert.equal(f.result.dataset.state, "error");
    f.title.value = " ";
    await f.submit();
    assert.equal(f.result.dataset.state, "insufficient");
    assert.equal(f.calls.length, 2);
});

test("registration link uses confirmed edited fields and does not save", async () => {
    const f = fixture();
    f.title.value = "Dune & Ørken";
    f.type.value = "COMIC";
    f.isbn.value = "";
    f.edition.value = "My edition";
    f.queue(200, []);
    await f.submit();
    const link = f.result.children[0];
    assert.equal(link.textContent, "Register this edition");
    const params = new URLSearchParams(link.href.split("#")[1]);
    assert.equal(params.get("action"), "register");
    assert.equal(params.get("title"), "Dune & Ørken");
    assert.equal(params.get("type"), "COMIC");
    assert.equal(params.get("authors"), "Frank Herbert");
    assert.equal(params.get("edition"), "My edition");
    assert.equal(params.has("isbnEan"), false);
    assert.deepEqual(f.calls.map(c => c.url), ["/api/collection/csrf", "/api/collection/duplicates"]);
    f.form.input();
    assert.equal(f.result.children.length, 0);
});

test("matching entry links to its existing registration rather than saving", async () => {
    const f = fixture();
    f.type.value = "BOOK";
    f.queue(200, [{item, codeMatch:true, titleTypeMatch:false}]);
    await f.submit();
    const open = f.result.children[0].children[0].children[1];
    assert.equal(open.textContent, "Open existing registration");
    assert.equal(open.href, "/collection.html#item=42");
    assert.equal(f.result.children[1].textContent, "Register this edition");
    assert.equal(f.calls.length, 2);
});

test("failed duplicate check has no registration link", async () => {
    const f = fixture();
    f.type.value = "BOOK";
    f.queue(500, {});
    await f.submit();
    assert.equal(f.result.children.length, 0);
});

test("failed CSRF request does not contact duplicate endpoint", async () => {
    const f = fixture();
    f.type.value = "BOOK";
    f.queueCsrfFailure();
    await f.submit();
    assert.equal(f.result.dataset.state, "error");
    assert.equal(f.fields.disabled, false);
    assert.deepEqual(f.calls.map(c => c.url), ["/api/collection/csrf"]);
});
