package com.pycraft.client.script.param;

import com.google.gson.JsonObject;

public sealed interface ParamSchema
        permits IntParam, FloatParam, BoolParam, StringParam, KeyParam, SelectParam {

    String name();

    String typeName();

    Object defaultValue();

    Object validate(Object raw) throws IllegalArgumentException;

    JsonObject toJson();
}
