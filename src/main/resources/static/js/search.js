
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
            statusMessage.textContent = "Invalid ISBN. Check the number or search by title.";
            return;
        }

        if (!response.ok) {
            throw new Error("Request failed");
        }

        const books = await response.json();

        if (books.length === 0) {
            displayBooks(books, new Set());
            return;
        }

        const collectionResponse = await fetch("/api/collection");

        if (!collectionResponse.ok) {
            throw new Error("Unable to retrieve collection");
        }

        const collection = await collectionResponse.json();

        const savedIds = new Set(
            collection
                .filter(item => item.source === "OPEN_LIBRARY")
                .map(item => item.externalId)
        );

        displayBooks(books, savedIds);

    } catch (error) {

        console.error(error);

        statusMessage.textContent =
            "Search is unavailable right now. Try again or register the book manually in My Collection.";

    } finally {

        searchButton.disabled = false;
    }
}


function displayBooks(books, savedIds) {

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

        if (book.coverUrl) {

            const image = document.createElement("img");

            image.src = book.coverUrl;
            image.alt = book.title;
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
            book.publishYear ?? "Unknown year";


        // Create the collection button

        const addButton = document.createElement("button");

        addButton.className = "add-button";

        if (savedIds.has(book.externalId)) {

            addButton.textContent = "In collection";
            addButton.disabled = true;

        } else {

            addButton.textContent = "Add to collection";
        }


        addButton.addEventListener("click", async () => {

            await addToCollection(
                book,
                addButton,
                savedIds
            );
        });


        info.append(title, author, year, addButton);

        card.append(cover, info);

        searchResults.appendChild(card);
    });
}


async function getCsrfToken() {

    const response = await fetch("/api/collection/csrf");

    if (!response.ok) {
        throw new Error("Unable to retrieve CSRF token");
    }

    return await response.json();
}


async function addToCollection(book, button, savedIds) {

    button.disabled = true;
    button.textContent = "Adding...";

    try {

        const csrf = await getCsrfToken();

        const response = await fetch("/api/collection", {

            method: "POST",

            headers: {
                "Content-Type": "application/json",
                [csrf.headerName]: csrf.token
            },

            body: JSON.stringify(book)
        });


        if (response.status === 409) {

            throw new Error(
                "Book already exists or conflicts with existing data."
            );
        }


        if (!response.ok) {

            throw new Error(
                `Unable to add book (${response.status})`
            );
        }


        savedIds.add(book.externalId);

        button.textContent = "In collection";

        statusMessage.textContent =
            `${book.title} was added to your collection.`;

    } catch (error) {

        console.error(error);

        button.disabled = false;
        button.textContent = "Add to collection";

        statusMessage.textContent = error.message;
    }
}
