// Both collection and search pages use Spring Security's CSRF token.
async function getCsrfToken() {
    const response = await fetch("/api/collection/csrf");
    if (!response.ok) {
        throw new Error("Unable to retrieve CSRF token");
    }
    return await response.json();
}
