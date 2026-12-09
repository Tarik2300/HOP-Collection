
const collectionResults =
    document.getElementById("collection-results");

const statusMessage =
    document.getElementById("status-message");


document.addEventListener("DOMContentLoaded", loadCollection);


async function loadCollection() {

    statusMessage.textContent = "Loading collection...";

    try {

        const response = await fetch("/api/collection");

        if (!response.ok) {
            throw new Error("Unable to retrieve collection");
        }

        const collection = await response.json();

        displayCollection(collection);

    } catch (error) {

        console.error(error);

        statusMessage.textContent =
            "Unable to load collection.";
    }
}


function displayCollection(collection) {

    collectionResults.replaceChildren();

    if (collection.length === 0) {

        statusMessage.textContent =
            "Your collection is empty.";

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


        info.append(
            title,
            author,
            year,
            addedAt,
            removeButton
        );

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

        await loadCollection();

    } catch (error) {

        console.error(error);

        button.disabled = false;
        button.textContent = "Remove";

        statusMessage.textContent =
            "Unable to remove book. Please try again.";
    }
}
