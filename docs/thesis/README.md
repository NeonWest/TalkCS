# TalkCS thesis – LaTeX source

## Build
- **Overleaf:** upload the zip as a new project and click Recompile (pdfLaTeX, BibTeX run automatically).
- **Local:** `latexmk -pdf main.tex`  (or pdflatex → bibtex → pdflatex → pdflatex)
- **Lightweight alternative:** `tectonic -X compile main.tex` (`brew install tectonic`, ~20 MB; downloads only the packages it needs and caches them)

## Fill in before submitting
1. `main.tex`, lines 13–19: your surname, supervisor name and title, and department.
2. Put the signed **Thesis Topic Registration Form** next to `main.tex` as
   `topic_registration_form.pdf`. It replaces the red placeholder page automatically.
3. Put the official ELTE crest as `figures/elte_logo.png` (or `.pdf`). The ELTE IK thesis
   template ships it as `elte_cimer_szines`.
4. Take screenshots and save them in `figures/screenshots/` under these exact names.
   Each one replaces its grey placeholder box automatically. Use PNG and the light theme;
   only the theme comparison (`theme-dark.png`, `theme-light.png`) shows the dark theme.
   Keep every screenshot readable within half a page (the macro caps the height).

| File | What to capture |
|---|---|
| register.png | /register page |
| home.png | Home page, with posts in the feed and trending sidebars filled |
| category.png | A category page, Posts tab |
| composer.png | Create Post dialog with tags filled in and the "similar posts found" box visible |
| post.png | The comment thread of a post with one accepted answer (green) |
| badges.png | /profile/<user>/badges: the title and the milestone badges |
| profile.png | The profile card of someone else's profile (Follow button and level progress bar visible) |
| notifications.png | Notification bell opened, with a few notifications |
| chat.png | /chat with an open conversation |
| calendar.png | /calendar month view with events of several types |
| theme-dark.png, theme-light.png | The same page in both themes |
| backend-tests.png | `backend/build/reports/tests/test/index.html` opened in a browser after `./gradlew test` |
| frontend-tests.png | Terminal output of `npm test -- --run` |

## Structure
- `main.tex` – document skeleton and the fields to fill in
- `preamble.tex` – packages, page style, code listing style, screenshot macro
- `titlepage.tex`
- `chapters/` – introduction, userdoc, devdoc (it includes `testing` as its last section), conclusion, acknowledgements
- `figures/` – TikZ diagrams (architecture, sequence diagrams, ER, use case, wireframes, backend classes,
  voting class diagram, frontend layers) and `screenshots/`
- `references.bib`
