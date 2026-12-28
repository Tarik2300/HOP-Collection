
const collectionResults =
    document.getElementById("collection-results");

const statusMessage =
    document.getElementById("status-message");


const registrationForm = document.getElementById("registration-form");
const registrationStatus = document.getElementById("registration-status");
const registrationHeading = document.getElementById("registration-heading");
const cancelEdit = document.getElementById("cancel-edit");
const submitButton = registrationForm.querySelector('button[type="submit"]');
const duplicateButton = document.getElementById("check-duplicates");
const duplicateResults = document.getElementById("duplicate-results");
let editingId = null;
let collectionRequest = 0;
const registrationFields = ["title", "type", "authors", "isbnEan", "edition", "seriesName", "seriesNumber"];
const filterForm = document.getElementById("collection-filter-form");
const searchInput = document.getElementById("collection-search");
const typeFilter = document.getElementById("collection-type-filter");

filterForm.addEventListener("submit", (event) => {
    event.preventDefault();
    loadCollection();
});

document.getElementById("clear-filters").addEventListener("click", () => {
    filterForm.reset();
    loadCollection();
});

cancelEdit.addEventListener("click", () => {
    resetRegistrationForm();
    registrationStatus.textContent = "";
});

function clearDuplicateResults() {
    duplicateResults.replaceChildren();
    duplicateResults.hidden = true;
}

registrationForm.addEventListener("input", clearDuplicateResults);

function resetRegistrationForm() {
    clearDuplicateResults();
    editingId = null;
    registrationForm.reset();
    registrationHeading.textContent = "Register manually";
    submitButton.textContent = "Add to collection";
    cancelEdit.hidden = true;
    cancelEdit.textContent = "Cancel edit";
}

function editPublication(item) {
    if (submitButton.disabled) {
        return;
    }

    clearDuplicateResults();
    editingId = item.id;
    fillRegistrationForm(item);
    registrationHeading.textContent = "Edit publication";
    submitButton.textContent = "Save changes";
    cancelEdit.hidden = false;
    cancelEdit.textContent = "Cancel edit";
    registrationStatus.textContent = "";
    registrationForm.elements.namedItem("title").focus();
}

function fillRegistrationForm(publication) {
    registrationFields.forEach(field => {
        registrationForm.elements.namedItem(field).value = publication[field] ?? "";
    });
}

// A link from Home can prefill a new registration or open one in the current user's collection.
async function initializeCollection() {
    const params = new URLSearchParams(window.location.hash.slice(1));
    const register = params.get("action") === "register";
    const itemId = params.get("item");
    if (register || itemId) {
        // Consume once so reloading after a save cannot reopen the draft.
        window.history.replaceState(null, "", window.location.pathname + window.location.search);
    }

    if (register) {
        const publication = Object.fromEntries(registrationFields.map(field => [field, params.get(field)]));
        if (publication.title?.trim() && ["BOOK", "COMIC"].includes(publication.type)) {
            fillRegistrationForm(publication);
            registrationHeading.textContent = "Register from API";
            cancelEdit.hidden = false;
            cancelEdit.textContent = "Cancel registration";
            registrationStatus.textContent = "Review and correct the details before saving.";
            registrationForm.elements.namedItem("title").focus();
        }
    }

    // Only items returned by the existing authenticated collection API can be opened.
    const collection = await loadCollection();
    if (!register && itemId) {
        const item = collection?.find(item => String(item.id) === itemId);
        if (item) {
            editPublication(item);
        } else {
            registrationStatus.textContent = "Registration not found in your collection.";
        }
    }
}

document.addEventListener("DOMContentLoaded", initializeCollection);

function compareField(label, entered, stored, equivalent = false) {
    const normalize = value => String(value ?? "").trim().replace(/\s+/g, " ").toLowerCase();
    const difference = !normalize(entered) || !normalize(stored)
        ? "missing information"
        : equivalent || normalize(entered) === normalize(stored) ? "same" : "different";
    return label + ": entered " + (entered || "unknown")
        + " / stored " + (stored || "unknown") + " (" + difference + ")";
}

function displayDuplicateMatches(matches, publication) {
    duplicateResults.replaceChildren();
    duplicateResults.hidden = false;
    const heading = document.createElement("strong");
    heading.textContent = matches.length
        ? "Possible duplicates – verify the edition before saving."
        : "No possible duplicates found using these details.";
    duplicateResults.appendChild(heading);

    matches.forEach(match => {
        const item = match.item;
        const summary = document.createElement("p");
        summary.textContent = item.title + " (" + item.type + ") – "
            + (match.codeMatch ? "ISBN/EAN match" : "Title and type match");
        const list = document.createElement("ul");
        [
            compareField("Title", publication.title, item.title),
            compareField("Type", publication.type, item.type),
            compareField("ISBN/EAN", publication.isbnEan, item.isbnEan, match.codeMatch),
            compareField("Author", publication.authors, item.authors),
            compareField("Edition", publication.edition, item.edition),
            compareField("Series", publication.seriesName, item.seriesName),
            compareField("Series number", publication.seriesNumber, item.seriesNumber)
        ].forEach(text => {
            const row = document.createElement("li");
            row.textContent = text;
            list.appendChild(row);
        });
        duplicateResults.append(summary, list);
    });
}

async function checkDuplicates(publication, csrf, excludedId) {
    const url = "/api/collection/duplicates"
        + (excludedId === null ? "" : "?excludeId=" + encodeURIComponent(excludedId));
    const response = await fetch(url, {
        method: "POST",
        headers: {
            "Content-Type": "application/json",
            [csrf.headerName]: csrf.token
        },
        body: JSON.stringify(publication)
    });

    if (response.status === 400) {
        registrationStatus.textContent =
            "Check your title, type and ISBN/EAN. A code is optional, but must be valid if entered.";
        return null;
    }
    if (!response.ok) {
        throw new Error("Unable to check for duplicates");
    }
    return await response.json();
}

duplicateButton.addEventListener("click", async () => {
    if (!registrationForm.reportValidity()) {
        return;
    }
    const publication = Object.fromEntries(new FormData(registrationForm));
    const excludedId = editingId;
    duplicateButton.disabled = true;
    submitButton.disabled = true;
    cancelEdit.disabled = true;
    clearDuplicateResults();
    registrationStatus.textContent = "Checking collection...";
    try {
        const csrf = await getCsrfToken();
        const matches = await checkDuplicates(publication, csrf, excludedId);
        if (matches !== null) {
            if (JSON.stringify(publication) !== JSON.stringify(Object.fromEntries(new FormData(registrationForm)))
                    || editingId !== excludedId) {
                registrationStatus.textContent = "Details changed. Check again.";
                return;
            }
            displayDuplicateMatches(matches, publication);
            registrationStatus.textContent = "";
        }
    } catch (error) {
        console.error(error);
        registrationStatus.textContent = "Unable to check duplicates. Please try again.";
    } finally {
        duplicateButton.disabled = false;
        submitButton.disabled = false;
        cancelEdit.disabled = false;
    }
});

registrationForm.addEventListener("submit", async (event) => {
    event.preventDefault();

    const button = submitButton;
    const publication = Object.fromEntries(new FormData(registrationForm));

    if (!publication.title.trim()) {
        registrationStatus.textContent = "Please enter a title.";
        return;
    }

    button.disabled = true;
    duplicateButton.disabled = true;
    cancelEdit.disabled = true;
    const isEditing = editingId !== null;
    const excludedId = editingId;
    clearDuplicateResults();
    registrationStatus.textContent = "Saving...";

    try {
        const csrf = await getCsrfToken();
        const matches = await checkDuplicates(publication, csrf, excludedId);
        if (matches === null) {
            return;
        }
        if (JSON.stringify(publication) !== JSON.stringify(Object.fromEntries(new FormData(registrationForm)))
                || editingId !== excludedId) {
            registrationStatus.textContent = "Details changed. Check again.";
            return;
        }
        if (matches.length) {
            displayDuplicateMatches(matches, publication);
            const details = matches.map(({item, codeMatch}) =>
                item.title + " (" + item.type + ")\n"
                + [
                    compareField("ISBN/EAN", publication.isbnEan, item.isbnEan, codeMatch),
                    compareField("Author", publication.authors, item.authors),
                    compareField("Edition", publication.edition, item.edition),
                    compareField("Series", publication.seriesName, item.seriesName),
                    compareField("Series number", publication.seriesNumber, item.seriesNumber)
                ].join("\n")).join("\n\n");
            const confirmed = window.confirm("Possible duplicates – verify the edition.\n\n"
                + details + "\n\nSave anyway?");
            if (!confirmed) {
                registrationStatus.textContent = "Not saved. You can change the details or cancel.";
                return;
            }
        }
        const path = isEditing ? `/api/collection/${excludedId}` : "/api/collection/manual";
        const url = path + (matches.length ? "?confirmDuplicate=true" : "");
        const response = await fetch(url, {
            method: isEditing ? "PUT" : "POST",
            headers: {
                "Content-Type": "application/json",
                [csrf.headerName]: csrf.token
            },
            body: JSON.stringify(publication)
        });

        if (response.status === 400) {
            registrationStatus.textContent =
                "Check your title, type and ISBN/EAN. A code is optional, but must be valid if entered.";
            return;
        }

        if (response.status === 409) {
            registrationStatus.textContent = "A possible duplicate was found. Check again before saving.";
            return;
        }
        if (!response.ok) {
            throw new Error("Unable to save publication");
        }

        resetRegistrationForm();
        registrationStatus.textContent = isEditing ? "Changes saved." : "Added to your collection.";
        await loadCollection();
    } catch (error) {
        console.error(error);
        registrationStatus.textContent = "Unable to save. Please try again.";
    } finally {
        button.disabled = false;
        duplicateButton.disabled = false;
        cancelEdit.disabled = false;
    }
});


async function loadCollection() {

    const request = ++collectionRequest;
    statusMessage.textContent = "Loading collection...";

    try {

        const params = new URLSearchParams();
        if (searchInput.value.trim()) {
            params.set("q", searchInput.value.trim());
        }
        if (typeFilter.value) {
            params.set("type", typeFilter.value);
        }
        const query = params.toString();
        const response = await fetch(query ? "/api/collection?" + query : "/api/collection");

        if (!response.ok) {
            throw new Error("Unable to retrieve collection");
        }

        const collection = await response.json();

        if (request === collectionRequest) {
            displayCollection(collection, query !== "");
            return collection;
        }

    } catch (error) {

        console.error(error);

        if (request === collectionRequest) {
            statusMessage.textContent = "Unable to load collection.";
        }
    }
}


function displayCollection(collection, hasFilters = false) {

    collectionResults.replaceChildren();

    if (collection.length === 0) {

        statusMessage.textContent =
            hasFilters ? "No items match your search." : "Your collection is empty.";

        return;
    }

    statusMessage.textContent =
        `${collection.length} items in your collection`;


    collection.forEach(item => {

        const card = document.createElement("article");
        card.className = "book-card";

        const cover = document.createElement("div");
        cover.className = "book-cover";

        if (item.coverUrl) {

            const image = document.createElement("img");

            image.referrerPolicy = "no-referrer";
            image.src = item.coverUrl;
            image.alt = item.title;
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
        title.textContent = item.title;

        const author = document.createElement("p");
        author.textContent =
            item.authors || "Unknown author";

        const year = document.createElement("p");
        year.textContent =
            item.publishYear ?? "Unknown year";

        const addedAt = document.createElement("p");

        addedAt.textContent =
            "Added: " + new Date(item.addedAt)
                .toLocaleDateString();


        const removeButton =
            document.createElement("button");

        removeButton.className = "remove-button";
        removeButton.textContent = "Remove";


        removeButton.addEventListener("click", async () => {

            const confirmed = window.confirm(
                `Remove "${item.title}" from your collection?`
            );

            if (confirmed) {
                await removeFromCollection(item.id, removeButton);
            }
        });


        const type = document.createElement("p");
        type.textContent = item.type === "COMIC" ? "Comic" : "Book";

        info.append(title, type, author, year);

        const details = [
            ["ISBN/EAN", item.isbnEan],
            ["Edition", item.edition],
            ["Series", item.seriesName],
            ["Series number", item.seriesNumber]
        ];

        details.forEach(([label, value]) => {
            if (value) {
                const detail = document.createElement("p");
                detail.textContent = label + ": " + value;
                info.appendChild(detail);
            }
        });

        const editButton = document.createElement("button");
        editButton.className = "edit-button";
        editButton.textContent = "Edit";
        editButton.addEventListener("click", () => editPublication(item));

        info.append(addedAt, editButton, removeButton);

        card.append(cover, info);

        collectionResults.appendChild(card);
    });
}


async function getCsrfToken() {

    const response = await fetch("/api/collection/csrf");

    if (!response.ok) {
        throw new Error("Unable to retrieve CSRF token");
    }

    return await response.json();
}


async function removeFromCollection(id, button) {

    button.disabled = true;
    button.textContent = "Removing...";

    try {

        const csrf = await getCsrfToken();

        const response = await fetch(`/api/collection/${id}`, {

            method: "DELETE",

            headers: {
                [csrf.headerName]: csrf.token
            }
        });

        if (!response.ok) {
            throw new Error("Unable to remove book");
        }

        if (editingId === id) {
            resetRegistrationForm();
            registrationStatus.textContent = "";
        }
        await loadCollection();

    } catch (error) {

        console.error(error);

        button.disabled = false;
        button.textContent = "Remove";

        statusMessage.textContent =
            "Unable to remove book. Please try again.";
    }
}
