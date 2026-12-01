/**
 * Java object serialization: report snapshots, per-user settings and the offline bug export, saved as {@code .ser}
 * files. Every file is read through one whitelist ({@code ObjectInputFilter}) and every class declares a
 * {@code serialVersionUID}, so a foreign or incompatible file is refused with a clear message.
 * <p>Owner: Arham.</p>
 */
package com.bugtrack.snapshot;
