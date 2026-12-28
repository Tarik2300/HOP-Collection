
const searchForm = document.getElementById("search-form");
const searchInput = document.getElementById("search-input");
const searchResults = document.getElementById("search-results");
const statusMessage = document.getElementById("status-message");
const searchButton = searchForm.querySelector("button");


searchForm.addEventListener("submit", async (event) => {

    event.preventDefault();

    const query = searchInput.value.trim();

    if (!query) {
        return;
    }

    await searchBooks(query);
});


async function searchBooks(query) {

    searchResults.replaceChildren();
    statusMessage.textContent = "Searching...";
    searchButton.disabled = true;

    try {

        const response = await fetch(
            `/api/books/search?q=${encodeURIComponent(query)}`
        );

        if (response.status === 400) {
            statusMessage.textContent = "Invalid search. Use a valid ISBN or a title/author (max. 200 characters).";
            return;
        }

        if (!response.ok) {
            throw new Error("Request failed");
        }

        const books = await response.json();

        displayBooks(books);

    } catch (error) {

        console.error(error);

        statusMessage.textContent =
            "Search is unavailable right now. Try again or register the book manually in My Collection.";

    } finally {

        searchButton.disabled = false;
    }
}


function displayBooks(books) {

    searchResults.replaceChildren();

    if (books.length === 0) {

        statusMessage.textContent = "No books found. Try another search or register manually in My Collection.";
        return;
    }

    statusMessage.textContent =
        `Showing ${books.length} results`;


    books.forEach(book => {

        const card = document.createElement("article");
        card.className = "book-card";

        const cover = document.createElement("div");
        cover.className = "book-cover";

        const coverUrl = book.edition?.coverUrl || book.coverUrl;

        if (coverUrl) {

            const image = document.createElement("img");

            image.referrerPolicy = "no-referrer";
            image.src = coverUrl;
            image.alt = book.edition?.coverUrl ? "Edition cover" : "Work cover";
            image.loading = "lazy";

            image.addEventListener("error", () => {
                cover.replaceChildren("No cover available");
            });

            cover.appendChild(image);

        } else {

            cover.textContent = "No cover available";
        }


        const info = document.createElement("div");
        info.className = "book-info";

        const title = document.createElement("h3");
        title.textContent = book.title;

        const author = document.createElement("p");

        author.textContent = book.authors?.length
            ? book.authors.join(", ")
            : "Unknown author";

        const year = document.createElement("p");

        year.textContent =
            book.publishYear ? `First published: ${book.publishYear}` : "Unknown year";


        const edition = document.createElement("p");
        const details = book.edition;
        if (details) {
            edition.textContent = [
                "Suggested edition",
                details.title,
                details.publishers?.join(", "),
                details.publishDate,
                details.isbns?.length ? `ISBN: ${details.isbns.join(", ")}` : "No ISBN available"
            ].filter(Boolean).join(" · ");
        } else {
            edition.textContent = "No edition metadata available";
        }

        info.append(title, author, year, edition, createEditionCheck(book));

        card.append(cover, info);

        searchResults.appendChild(card);
    });
}


// PB-16: let the collector confirm the metadata before checking.
// The same read-only duplicate endpoint is also used by manual registration.
function createEditionCheck(book) {
    const panel = document.createElement("details");
    panel.className = "edition-check";
    const summary = document.createElement("summary");
    summary.textContent = "Check my collection / register";

    const form = document.createElement("form");
    const fields = document.createElement("fieldset");
    const edition = book.edition;
    const input = (labelText, value, maxLength) => {
        const label = document.createElement("label");
        label.textContent = labelText;
        const field = document.createElement("input");
        field.type = "text";
        field.value = value || "";
        field.maxLength = maxLength;
        label.appendChild(field);
        fields.appendChild(label);
        return field;
    };

    const title = input("Title", edition?.title || book.title, 1000);
    const typeLabel = document.createElement("label");
    typeLabel.textContent = "Type";
    const type = document.createElement("select");
    for (const [value, label] of [["", "Choose type"], ["BOOK", "Book"], ["COMIC", "Comic"]]) {
        const option = document.createElement("option");
        option.value = value;
        option.textContent = label;
        type.appendChild(option);
    }
    typeLabel.appendChild(type);
    fields.appendChild(typeLabel);

    const isbn = input("ISBN/EAN (optional)", edition?.isbns?.[0], 32);
    const authors = input("Author (optional)", book.authors?.join(", "), 2000);
    const editionInfo = input("Edition (optional)",
        [edition?.publishers?.join(", "), edition?.publishDate].filter(Boolean).join(", "), 255);
    const series = input("Series (optional)", "", 255);
    const number = input("Series number (optional)", "", 255);

    const button = document.createElement("button");
    button.type = "submit";
    button.textContent = "Confirm and check";
    fields.appendChild(button);

    const result = document.createElement("div");
    result.className = "edition-check-result";
    result.setAttribute("role", "status");
    result.hidden = true;

    form.addEventListener("input", () => {
        result.hidden = true;
        result.replaceChildren();
    });

    form.addEventListener("submit", async event => {
        event.preventDefault();
        const data = {
            title: title.value.trim(),
            type: type.value,
            isbnEan: isbn.value.trim() || null,
            authors: authors.value.trim() || null,
            edition: editionInfo.value.trim() || null,
            seriesName: series.value.trim() || null,
            seriesNumber: number.value.trim() || null
        };
        await checkEdition(data, fields, result);
    });

    form.append(fields, result);
    panel.append(summary, form);
    return panel;
}

async function checkEdition(data, fields, result) {
    if (!data.title || !["BOOK", "COMIC"].includes(data.type)) {
        showEditionResult(result, "insufficient", "Insufficient information. Confirm a title and type.");
        return;
    }

    fields.disabled = true;
    showEditionResult(result, "loading", "Checking your collection...");
    try {
        const csrf = await getCsrfToken();
        const response = await fetch("/api/collection/duplicates", {
            method: "POST",
            headers: {"Content-Type": "application/json", [csrf.headerName]: csrf.token},
            body: JSON.stringify(data)
        });
        if (response.status === 400) {
            showEditionResult(result, "insufficient", "Invalid information. Check ISBN/EAN and other fields.");
            return;
        }
        if (!response.ok) {
            throw new Error("Duplicate check failed");
        }
        const matches = await response.json();
        if (!Array.isArray(matches)) {
            throw new Error("Invalid duplicate response");
        }
        renderEditionMatches(result, matches);
        const register = document.createElement("a");
        register.className = "register-edition-link";
        register.textContent = "Register this edition";
        register.href = registrationLink(data);
        result.appendChild(register);
    } catch (error) {
        showEditionResult(result, "error", "Could not check your collection. Try again.");
    } finally {
        fields.disabled = false;
    }
}

// The fragment transfers the confirmed form values without an extra server endpoint.
function registrationLink(data) {
    const params = new URLSearchParams({action: "register"});
    for (const [field, value] of Object.entries(data)) {
        if (value) params.set(field, value);
    }
    return "/collection.html#" + params.toString();
}

function showEditionResult(result, state, message) {
    result.replaceChildren();
    result.dataset.state = state;
    result.textContent = message;
    result.hidden = false;
}

function renderEditionMatches(result, matches) {
    if (!matches.length) {
        showEditionResult(result, "clear",
            "No match found on the information provided. This does not guarantee a different edition is absent.");
        return;
    }

    const codeMatch = matches.some(match => match.codeMatch);
    showEditionResult(result, codeMatch ? "code" : "possible",
        codeMatch ? "Matching ISBN/EAN found. Compare the edition details."
            : "Possible duplicate: title and type match. Compare the edition details.");

    const list = document.createElement("ul");
    for (const match of matches) {
        const item = match.item;
        const row = document.createElement("li");
        const metadata = [item.title, item.type, item.authors,
            item.isbnEan ? `ISBN/EAN: ${item.isbnEan}` : "No ISBN/EAN",
            item.edition || "Edition unknown", item.seriesName, item.seriesNumber]
            .filter(Boolean).join(" · ");
        row.textContent = (match.codeMatch ? "Code match: " : "Title/type match: ") + metadata;
        if (item.id != null) {
            const open = document.createElement("a");
            open.textContent = "Open existing registration";
            open.href = "/collection.html#item=" + encodeURIComponent(item.id);
            row.append(" ", open);
        }
        list.appendChild(row);
    }
    result.appendChild(list);
}


async function getCsrfToken() {

    const response = await fetch("/api/collection/csrf");

    if (!response.ok) {
        throw new Error("Unable to retrieve CSRF token");
    }

    return await response.json();
}
