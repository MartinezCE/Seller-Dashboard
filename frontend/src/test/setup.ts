import '@testing-library/jest-dom/vitest'

// jsdom doesn't implement scrollTo; stub it so components that scroll to
// top on page change don't spam "Not implemented" warnings in test output.
window.scrollTo = () => { }
