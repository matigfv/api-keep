window.env = {
  environment: "production",
  keycloak: {
    clientId: "fe-keep",
    realm: "keep",
    url: "http://localhost:8180",
  },
  backend: {
    api: "/v1",
    websocketUrl: window.location.origin,
  },
};
