# Protocol

`tree-sitter-process` reads commands from its standard input and writes answers to its standard output. It ends with the
code 0 when its input closes. It ends with another code after bytes that are not a command, because it then does not
know where the next command starts.

At its start, it lowers its priority: a niceness of 10 on Linux and macOS, and below normal on Windows.

## Frames

Each command and each answer is one frame. All numbers are little-endian.

| Field     | Type  |
|-----------|-------|
| Type      | `u8`  |
| Length    | `u32` |
| `payload` | bytes |

A command has at most 16 MiB.

## Hello

The process sends one frame of the type `0x81` before it reads the first command. Read it before you send a command. It
can be larger than the buffer of a pipe, and the process then waits until you read it.

| Field             | Type     |
|-------------------|----------|
| Protocol version  | `u16`, 1 |
| Count of grammars | `u8`     |
| Grammars          | List     |

Each grammar has these fields:

| Field           | Type                      |
|-----------------|---------------------------|
| Id              | `u8`, Kotlin is 1, Java 2 |
| Count of kinds  | `u16`                     |
| Kinds           | Names, the first has id 0 |
| Count of fields | `u16`                     |
| Fields          | Names, the first has id 1 |

A name is a `u16` length and UTF-8 bytes.

## Parse

The only command has the type `0x01`.

| Field      | Type  |
|------------|-------|
| Request id | `u32` |
| Grammar id | `u8`  |
| Source     | UTF-8 |

The process answers each request in order, with nodes or an error.

### Nodes

The answer has the type `0x82`. It has the request id as `u32` and then the nodes of the tree. A node comes directly
before its children.

| Field        | Type  | Value                                                                 |
|--------------|-------|-----------------------------------------------------------------------|
| Kind         | `u16` | The id of the kind, or `0xFFFF` for source that is not in the grammar |
| Field        | `u8`  | The id of the field in the parent, or 0                               |
| Flags        | `u8`  | 1 named, 2 error, 4 missing                                           |
| Start        | `u32` | The offset of the first byte in the source                            |
| End          | `u32` | The offset after the last byte                                        |
| Subtree size | `u32` | The count of the nodes in the subtree, with the node itself           |

### Error

The answer has the type `0x83`.

| Field      | Type  | Value                                                |
|------------|-------|------------------------------------------------------|
| Request id | `u32` |                                                      |
| Reason     | `u8`  | 1 unknown grammar, 2 no tree, 3 more than 4 Mi nodes |
