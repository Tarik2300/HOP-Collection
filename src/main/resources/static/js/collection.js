
const collectionResults =
    document.getElementById("collection-results");

const statusMessage =
    document.getElementById("status-message");


const registrationForm = document.getElementById("registration-form");
const registrationStatus = document.getElementById("registration-status");
const registrationHeading = document.getElementById("registration-heading");
const cancelEdit = document.getElementById("cancel-edit");
const submitButton = registrationForm.querySelector('button[type="submit"]');
let editingId = null;
let collectionRequest = 0;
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

function resetRegistrationForm() {
    editingId = null;
    registrationForm.reset();
    registrationHeading.textContent = "Register manually";
    submitButton.textContent = "Add to collection";
    cancelEdit.hidden = true;
}

function editPublication(item) {
    if (submitButton.disabled) {
        return;
    }

    editingId = item.id;
    const fields = ["title", "type", "authors", "isbnEan", "edition", "seriesName", "seriesNumber"];
    fields.forEach(field => {
        registrationForm.elements.namedItem(field).value = item[field] ?? "";
    });
    registrationHeading.textContent = "Edit publication";
    submitButton.textContent = "Save changes";
    cancelEdit.hidden = false;
    registrationStatus.textContent = "";
    registrationForm.elements.namedItem("title").focus();
}

document.addEventListener("DOMContentLoaded", loadCollection);

registrationForm.addEventListener("submit", async (event) => {
    event.preventDefault();

    const button = submitButton;
    const publication = Object.fromEntries(new FormData(registrationForm));

    if (!publication.title.trim()) {
        registrationStatus.textContent = "Please enter a title.";
        return;
    }

    button.disabled = true;
    cancelEdit.disabled = true;
    const isEditing = editingId !== null;
    registrationStatus.textContent = "Saving...";

    try {
        const csrf = await getCsrfToken();
        const url = isEditing ? `/api/collection/${editingId}` : "/api/collection/manual";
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
