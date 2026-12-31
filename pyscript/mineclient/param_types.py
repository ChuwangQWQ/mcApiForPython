"""Type markers used by the compact ``class PARAM`` schema syntax."""

from __future__ import annotations

from typing import Any, ClassVar


class _FieldSpec:
    __slots__ = ("kind", "arguments")

    def __init__(self, kind: str, arguments: tuple[Any, ...] = ()) -> None:
        self.kind = kind
        self.arguments = arguments

    def __repr__(self) -> str:
        name = f"TYPES.{self.kind.upper()}"
        if not self.arguments:
            return name
        rendered = ", ".join(repr(argument) for argument in self.arguments)
        return f"{name}[{rendered}]"


class _FieldMarker:
    kind: ClassVar[str]

    @classmethod
    def __class_getitem__(cls, arguments: Any) -> _FieldSpec:
        values = arguments if isinstance(arguments, tuple) else (arguments,)
        return _FieldSpec(cls.kind, _normalize(cls.kind, values))


def _normalize(kind: str, arguments: tuple[Any, ...]) -> tuple[Any, ...]:
    if kind == "bool":
        if arguments:
            raise TypeError("TYPES.BOOL does not accept arguments")
        return ()

    if kind == "int":
        if len(arguments) not in (0, 2):
            raise TypeError("TYPES.INT accepts either no arguments or [min, max]")
        normalized = tuple(_integer(argument, "INT") for argument in arguments)
        if normalized and normalized[0] > normalized[1]:
            raise ValueError("TYPES.INT min must not exceed max")
        return normalized

    if kind == "float":
        if len(arguments) not in (0, 2, 3):
            raise TypeError(
                "TYPES.FLOAT accepts no arguments, [min, max], or [min, max, precision]"
            )
        normalized = tuple(_number(argument, "FLOAT") for argument in arguments)
        if normalized and normalized[0] > normalized[1]:
            raise ValueError("TYPES.FLOAT min must not exceed max")
        if len(normalized) == 3 and normalized[2] <= 0:
            raise ValueError("TYPES.FLOAT precision must be greater than zero")
        return normalized

    if kind == "string":
        if len(arguments) not in (0, 1):
            raise TypeError("TYPES.STRING accepts either no arguments or [max_len]")
        if not arguments:
            return ()
        maximum = _integer(arguments[0], "STRING")
        if maximum < 0:
            raise ValueError("TYPES.STRING max_len must be non-negative")
        return (maximum,)

    if kind == "key":
        normalized = []
        for argument in arguments:
            if not isinstance(argument, str):
                raise TypeError("TYPES.KEY allowed values must be strings")
            normalized.append(argument)
        return tuple(normalized)

    if kind == "select":
        if not arguments:
            raise TypeError("TYPES.SELECT requires at least one string option")
        normalized = []
        for argument in arguments:
            if not isinstance(argument, str) or not argument.strip():
                raise TypeError("TYPES.SELECT options must be non-blank strings")
            normalized.append(argument)
        if len(set(normalized)) != len(normalized):
            raise ValueError("TYPES.SELECT options must not contain duplicates")
        return tuple(normalized)

    raise TypeError(f"unknown parameter type: {kind}")


def _integer(value: Any, type_name: str) -> int:
    if isinstance(value, bool) or not isinstance(value, int):
        raise TypeError(f"TYPES.{type_name} arguments must be integers")
    return value


def _number(value: Any, type_name: str) -> int | float:
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise TypeError(f"TYPES.{type_name} arguments must be numbers")
    return value


class TYPES:
    """Type-expression namespace for compact PARAM declarations."""

    class BOOL(_FieldMarker):
        kind = "bool"

    class INT(_FieldMarker):
        kind = "int"

    class FLOAT(_FieldMarker):
        kind = "float"

    class STRING(_FieldMarker):
        kind = "string"

    class KEY(_FieldMarker):
        kind = "key"

    class SELECT(_FieldMarker):
        kind = "select"


__all__ = ["TYPES"]
