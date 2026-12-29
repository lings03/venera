# Import Comic

## Introduction

Venera supports importing comics from local files.
However, the comic files must be in a specific format.

## Restore Local Downloads

If you migrated the app and kept the local download folder but lost `local.db`,
you can restore the local database by scanning the current local path.

- Open `收藏` -> `本地漫画` -> `扫描`.
- The app scans the current local storage path and rebuilds entries.
- It does not copy files or add favorites.
- Duplicates (same title or directory) are skipped.

Make sure the local storage path in Settings points to the folder that contains
the downloaded comics before running this.

## Comic Directory

A directory considered as a comic directory only if it follows one of the following two types of
structure:

**Without Chapter**

```
comic_directory
├── cover.[ext]
├── img1.[ext]
├── img2.[ext]
├── img3.[ext]
├── ...
```

**With Chapter**

```
comic_directory
├── cover.[ext]
├── chapter1
│   ├── img1.[ext]
│   ├── img2.[ext]
│   ├── img3.[ext]
│   ├── ...
├── chapter2
│   ├── img1.[ext]
│   ├── img2.[ext]
│   ├── img3.[ext]
│   ├── ...
├── ...
```

The file name can be anything, but the extension must be a valid image extension.

The page order is determined by the file name. App will sort the files by name and display them in
that order.

Cover image is optional.
If there is a file named `cover.[ext]` in the directory, it will be considered as the cover image.
Otherwise, the first image will be considered as the cover image.

The directory name becomes the comic title. Chapter titles default to directory names.

### Optional chapter names and order

When importing a new book or scanning for books, Venera reads the
[Venera Prime chapter index](https://github.com/venera-app/venera-prime/commit/8e369c5d5e4cb875afd286b305fc6e4cbf9419ee)
from `venera_chapters.json` in the book's root directory. For example, a book with folders
`001` and `bonus` can open with the special chapter first.

```json
{
  "chapters": {
    "bonus": "Prologue",
    "001": "The first day"
  }
}
```

Only existing chapter folders with images are matched. Other folders follow in their usual order.
Missing folders and invalid entries are skipped. An unreadable index or one larger than 2 MiB
falls back to folder names. A scan does not rearrange books already in the library.

The same index works inside a multi-chapter archive. Explicit chapter metadata in the archive
takes priority. Migration ZIPs include an index for downloaded chapters when the book has none.
Export leaves the original files unchanged.

## Archive

Venera supports importing comics from archive files.

The archive file must
follow [Comic Book Archive](https://en.wikipedia.org/wiki/Comic_book_archive_file) format.

Currently, Venera supports the following archive formats:

- `.cbz`
- `.cb7`
- `.zip`
- `.7z`

Imported comics can be exported as CBZ or EPUB from their local detail page.
