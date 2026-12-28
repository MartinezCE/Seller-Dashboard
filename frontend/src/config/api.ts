const currentHost = window.location.host;       // e.g. vm-xxx-3000.example.test
const backendHost = currentHost.replace("3000", "8080"); // e.g. vm-xxx-8080.example.test
export const baseURL = `${window.location.protocol}//${backendHost}`;
