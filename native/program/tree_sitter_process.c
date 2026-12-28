#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#ifdef _WIN32
#include <fcntl.h>
#include <io.h>
#include <windows.h>
#else
#include <unistd.h>
#endif

#include <tree_sitter/api.h>

#define TSP_PROTOCOL_VERSION 1

#define TSP_PARSE 0x01

#define TSP_HELLO 0x81
#define TSP_NODES 0x82
#define TSP_ERROR 0x83

#define TSP_ERROR_LANGUAGE 1
#define TSP_ERROR_PARSE 2
#define TSP_ERROR_TOO_MANY_NODES 3

#define TSP_HEADER_SIZE 5
#define TSP_PARSE_HEAD_SIZE 5
#define TSP_MAX_COMMAND ((uint32_t)16 * 1024 * 1024)
#define TSP_NODE_SIZE 16
#define TSP_NODE_SUBTREE_AT 12
#define TSP_MAX_NODES ((uint32_t)4 * 1024 * 1024)

#define TSP_NODE_NAMED 1
#define TSP_NODE_ERROR 2
#define TSP_NODE_MISSING 4

#define TSP_NICE 10

#define TSP_EXIT_PROTOCOL 2
#define TSP_EXIT_OUTPUT 3
#define TSP_EXIT_MEMORY 4

const TSLanguage* tree_sitter_kotlin(void);
const TSLanguage* tree_sitter_java(void);

typedef struct {
  uint8_t id;
  const TSLanguage* (*language)(void);
} TspGrammar;

static const TspGrammar tsp_grammars[] = {
    {1, tree_sitter_kotlin},
    {2, tree_sitter_java},
};

#define TSP_GRAMMAR_COUNT (sizeof(tsp_grammars) / sizeof(tsp_grammars[0]))

typedef struct {
  uint8_t* data;
  size_t len;
  size_t capacity;
} TspBuffer;

static uint32_t tsp_le32(const uint8_t* in) {
  return (uint32_t)in[0] | (uint32_t)in[1] << 8 | (uint32_t)in[2] << 16 | (uint32_t)in[3] << 24;
}

static void tsp_put_u16(uint8_t* out, uint16_t value) {
  out[0] = (uint8_t)value;
  out[1] = (uint8_t)(value >> 8);
}

static void tsp_put_u32(uint8_t* out, uint32_t value) {
  for (int i = 0; i < 4; i++) out[i] = (uint8_t)(value >> (8 * i));
}

static uint8_t* tsp_extend(TspBuffer* buffer, size_t count) {
  size_t needed = buffer->len + count;
  if (needed > buffer->capacity) {
    size_t capacity = buffer->capacity == 0 ? 4096 : buffer->capacity;
    while (capacity < needed) capacity *= 2;
    uint8_t* data = realloc(buffer->data, capacity);
    if (data == NULL) exit(TSP_EXIT_MEMORY);
    buffer->data = data;
    buffer->capacity = capacity;
  }
  uint8_t* start = buffer->data + buffer->len;
  buffer->len = needed;
  return start;
}

static void tsp_append_u16(TspBuffer* buffer, uint16_t value) {
  tsp_put_u16(tsp_extend(buffer, 2), value);
}

static void tsp_append_u32(TspBuffer* buffer, uint32_t value) {
  tsp_put_u32(tsp_extend(buffer, 4), value);
}

static void tsp_append_name(TspBuffer* buffer, const char* name) {
  size_t len = name == NULL ? 0 : strlen(name);
  if (len > UINT16_MAX) len = UINT16_MAX;
  tsp_append_u16(buffer, (uint16_t)len);
  if (len > 0) memcpy(tsp_extend(buffer, len), name, len);
}

static void tsp_send(uint8_t type, const uint8_t* payload, size_t len) {
  uint8_t header[TSP_HEADER_SIZE];
  header[0] = type;
  tsp_put_u32(header + 1, (uint32_t)len);
  if (fwrite(header, 1, sizeof(header), stdout) != sizeof(header) ||
      (len > 0 && fwrite(payload, 1, len, stdout) != len) || fflush(stdout) != 0) {
    exit(TSP_EXIT_OUTPUT);
  }
}

static void tsp_error(uint32_t request, uint8_t reason) {
  uint8_t payload[5];
  tsp_put_u32(payload, request);
  payload[4] = reason;
  tsp_send(TSP_ERROR, payload, sizeof(payload));
}

static void tsp_hello(TspBuffer* out) {
  out->len = 0;
  tsp_append_u16(out, TSP_PROTOCOL_VERSION);
  *tsp_extend(out, 1) = (uint8_t)TSP_GRAMMAR_COUNT;
  for (size_t i = 0; i < TSP_GRAMMAR_COUNT; i++) {
    const TSLanguage* language = tsp_grammars[i].language();
    uint32_t kinds = ts_language_symbol_count(language);
    uint32_t fields = ts_language_field_count(language);
    *tsp_extend(out, 1) = tsp_grammars[i].id;
    tsp_append_u16(out, (uint16_t)kinds);
    for (uint32_t kind = 0; kind < kinds; kind++) {
      tsp_append_name(out, ts_language_symbol_name(language, (TSSymbol)kind));
    }
    tsp_append_u16(out, (uint16_t)fields);
    for (uint32_t field = 1; field <= fields; field++) {
      tsp_append_name(out, ts_language_field_name_for_id(language, (TSFieldId)field));
    }
  }
  tsp_send(TSP_HELLO, out->data, out->len);
}

static void tsp_append_node(TspBuffer* out, const TSTreeCursor* cursor) {
  TSNode node = ts_tree_cursor_current_node(cursor);
  TSFieldId field = ts_tree_cursor_current_field_id(cursor);
  uint8_t flags = 0;
  if (ts_node_is_named(node)) flags |= TSP_NODE_NAMED;
  if (ts_node_is_error(node)) flags |= TSP_NODE_ERROR;
  if (ts_node_is_missing(node)) flags |= TSP_NODE_MISSING;
  uint8_t* record = tsp_extend(out, TSP_NODE_SIZE);
  tsp_put_u16(record, ts_node_symbol(node));
  record[2] = field <= UINT8_MAX ? (uint8_t)field : 0;
  record[3] = flags;
  tsp_put_u32(record + 4, ts_node_start_byte(node));
  tsp_put_u32(record + 8, ts_node_end_byte(node));
  tsp_put_u32(record + TSP_NODE_SUBTREE_AT, 1);
}

static bool tsp_append_nodes(TspBuffer* out, TspBuffer* open, TSTreeCursor* cursor) {
  size_t first = out->len;
  uint32_t count = 0;
  open->len = 0;
  for (;;) {
    if (count == TSP_MAX_NODES) return false;
    tsp_append_u32(open, count);
    tsp_append_node(out, cursor);
    count++;
    if (ts_tree_cursor_goto_first_child(cursor)) continue;
    for (;;) {
      open->len -= 4;
      uint32_t index = tsp_le32(open->data + open->len);
      tsp_put_u32(out->data + first + (size_t)index * TSP_NODE_SIZE + TSP_NODE_SUBTREE_AT, count - index);
      if (open->len == 0) return true;
      if (ts_tree_cursor_goto_next_sibling(cursor)) break;
      if (!ts_tree_cursor_goto_parent(cursor)) return true;
    }
  }
}

static const TSLanguage* tsp_language(uint8_t id) {
  for (size_t i = 0; i < TSP_GRAMMAR_COUNT; i++) {
    if (tsp_grammars[i].id == id) return tsp_grammars[i].language();
  }
  return NULL;
}

static void tsp_parse(TSParser* parser, const TspBuffer* command, TspBuffer* out, TspBuffer* open) {
  if (command->len < TSP_PARSE_HEAD_SIZE) exit(TSP_EXIT_PROTOCOL);
  uint32_t request = tsp_le32(command->data);
  const TSLanguage* language = tsp_language(command->data[4]);
  if (language == NULL || !ts_parser_set_language(parser, language)) {
    tsp_error(request, TSP_ERROR_LANGUAGE);
    return;
  }
  const char* source = (const char*)command->data + TSP_PARSE_HEAD_SIZE;
  uint32_t len = (uint32_t)(command->len - TSP_PARSE_HEAD_SIZE);
  TSTree* tree = ts_parser_parse_string(parser, NULL, source, len);
  if (tree == NULL) {
    ts_parser_reset(parser);
    tsp_error(request, TSP_ERROR_PARSE);
    return;
  }
  out->len = 0;
  tsp_append_u32(out, request);
  TSTreeCursor cursor = ts_tree_cursor_new(ts_tree_root_node(tree));
  bool is_complete = tsp_append_nodes(out, open, &cursor);
  ts_tree_cursor_delete(&cursor);
  ts_tree_delete(tree);
  if (is_complete) {
    tsp_send(TSP_NODES, out->data, out->len);
  } else {
    tsp_error(request, TSP_ERROR_TOO_MANY_NODES);
  }
}

static void tsp_lower_priority(void) {
#ifdef _WIN32
  SetPriorityClass(GetCurrentProcess(), BELOW_NORMAL_PRIORITY_CLASS);
#else
  int priority = nice(TSP_NICE);
  (void)priority;
#endif
}

int main(void) {
#ifdef _WIN32
  _setmode(_fileno(stdin), _O_BINARY);
  _setmode(_fileno(stdout), _O_BINARY);
#endif
  tsp_lower_priority();
  TSParser* parser = ts_parser_new();
  if (parser == NULL) return TSP_EXIT_MEMORY;
  TspBuffer command = {0};
  TspBuffer out = {0};
  TspBuffer open = {0};
  tsp_hello(&out);

  uint8_t header[TSP_HEADER_SIZE];
  for (;;) {
    size_t got = fread(header, 1, sizeof(header), stdin);
    if (got == 0) return 0;
    if (got != sizeof(header)) return TSP_EXIT_PROTOCOL;
    uint32_t len = tsp_le32(header + 1);
    if (header[0] != TSP_PARSE || len > TSP_MAX_COMMAND) return TSP_EXIT_PROTOCOL;
    command.len = 0;
    uint8_t* payload = tsp_extend(&command, len);
    if (len > 0 && fread(payload, 1, len, stdin) != len) return TSP_EXIT_PROTOCOL;
    tsp_parse(parser, &command, &out, &open);
  }
}
