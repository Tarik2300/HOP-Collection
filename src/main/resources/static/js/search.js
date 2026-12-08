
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

        if (!response.ok) {
            throw new Error("Request failed");
        }

        const books = await response.json();

        displayBooks(books);

    } catch (error) {

        console.error(error);

        statusMessage.textContent =
            "Unable to retrieve books. Please try again.";

    } finally {

        searchButton.disabled = false;
    }
}


function displayBooks(books) {

    searchResults.replaceChildren();

    if (books.length === 0) {

        statusMessage.textContent = "No books found.";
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

        info.append(title, author, year);
        card.append(cover, info);

        searchResults.appendChild(card);
    });
}
