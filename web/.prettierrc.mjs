/** @type {import("prettier").Config} */
export default {
    tabWidth: 4,
    useTabs: false,
    trailingComma: "es5",
    printWidth: 120,
    endOfLine: "lf",
    plugins: ["prettier-plugin-astro"],
    overrides: [
        {
            files: "*.astro",
            options: {
                parser: "astro",
            },
        },
    ],
};
