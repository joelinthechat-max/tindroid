# 6PIN website

Standalone React + TypeScript + Vite website. This project lives in `/website` so it does not change the Android app or its Gradle build.

## Requirements
- Node.js 20 or newer
- npm

## Local development
```bash
cd website
npm install
npm run dev
```

## Production build
```bash
cd website
npm install
npm run build
npm run preview
```

The production output is written to `website/dist`. The site intentionally avoids claims that planned encryption and recovery work is already shipped.

The website build is checked automatically by the `6PIN website build` GitHub Actions workflow on pushes to `6pin-website`.
