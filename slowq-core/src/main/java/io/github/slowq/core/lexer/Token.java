package io.github.slowq.core.lexer;

/** 词法单元（包内可见）。 */
final class Token {

    enum Type { WORD, NUMBER, STRING, QUOTED_IDENT, SYMBOL }

    final Type type;
    final String text;

    Token(Type type, String text) {
        this.type = type;
        this.text = text;
    }
}