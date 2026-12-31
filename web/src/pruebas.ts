import { cleanup } from "@testing-library/react";
import { afterEach, vi } from "vitest";

// jsdom no implementa del todo <dialog>.
HTMLDialogElement.prototype.showModal = function () {
  this.open = true;
};
HTMLDialogElement.prototype.close = function () {
  this.open = false;
  this.dispatchEvent(new Event("close"));
};

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  location.hash = "";
});
