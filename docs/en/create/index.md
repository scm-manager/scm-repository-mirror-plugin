---
title: Create Mirror
---

In addition to creating a new repository and importing an existing repository, SCM Manager offers a third mode: **Mirror Repository**.

The form can be used to define a source URL, optional credentials and a synchronization interval.
Source URLs must use HTTP or HTTPS. If the administrator enables HTTPS-only mirroring, the source must use HTTPS.
Below this, there are SCM Manager's usual information for the new repository.

User authentication can be disabled, configured with a username and password, or configured with a token using Basic Authentication.
Mutual TLS with a PKCS#12 client certificate is configured separately and can be combined with any user authentication option.

Optionally, there are different filters available (these filters have no effect on SVN repositories):

**Fast-Forward only**

If selected, changes on branches and tags will be rejected when they have been forced.

**Branches and Tags**

Add each glob pattern, for example `main`, `develop`, or `release/*`, by pressing Enter. Each confirmed pattern appears as a chip and can be removed individually. Only added patterns are saved; text still being typed is not saved. Only branches and tags matching an added pattern will be synchronized. If no patterns are added, branches and tags will not be filtered by name.

If these patterns are changed later, branches and tags that no longer match are removed from the mirror during the next synchronization,
even if the source repository has not changed.
Updates rejected by fast-forward or signature checks preserve the existing branch or tag.

**GPG Verification**

This can verify GPG signatures for branches and tags. For branches, the signature of the commit this branch points to will be checked, for tags this will check the signatures of the tag itself.

| Type | Effect |
|:---:|---|
| None | No verification will take place |
| Any Signature | Only branches and tags with a valid signature will be mirrored. |
| SCM User Signature | Branches and tags will only be mirrored, if they have a signature matching a public key of an SCM user. |
| Pre-defined Key List | Branches and tags will only be mirrored, if they have a signature matching one of the given public keys. |

Based on this data, SCM-Manager creates a new repository, and fetches the content from the external source.

Mirrored repositories are marked with a **Mirror** tag.
A gray tag indicates the ongoing first synchronization with the external source.
If the data synchronization was successful, the tag is green.
A red tag indicates errors during the synchronization.
If branches or tags were rejected due to a configured filter (other than the name patterns),
it is yellow.

The mirror settings like credentials, synchronization interval, and filters can also be changed later
using the corresponding [settings](../config) menu in the repository. The source URL **cannot** be changed after the creation.

![Create_Mirror Dialog in SCM-Manager](assets/create-dialog.png)

The synchronization status of a mirror is shown directly in the repository's code view as a banner:

- **While a synchronization is running**, a banner is displayed – "Data transfer" for the initial mirroring, "Mirror is being updated" for later runs – together with a single continuous progress bar.
- **If the last synchronization failed**, a red banner with a link to the mirror log is shown.
- **As long as there are no sources yet** (e.g. before the first successful run or for an empty source), the hint "No sources found for this branch." is displayed.

![Banner in SCM-Manager](assets/banner.png)

The synchronization results can be found in the "Mirror Log" in the navigation for the repository.

The log distinguishes rejected updates (`update rejected`, preserving existing refs), skipped new refs (`skipped`),
and removed existing refs (`deleted`). A filter reason follows the action after a colon.

![Mirror Log in SCM-Manager for a repository](assets/mirror-log.png)
