/*
 * This file is a part of md-sparrow.
 *
 * Copyright (c) 2026
 * Ivan Karlo <i.karlo@outlook.com> and contributors
 *
 * SPDX-License-Identifier: LGPL-3.0-or-later
 *
 * md-sparrow is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3.0 of the License, or (at your option) any later version.
 *
 * md-sparrow is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with md-sparrow.
 */
package io.github.yellowhammer.designerxml.cf;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.yellowhammer.designerxml.SamplesSubmodulePaths;
import io.github.yellowhammer.designerxml.SchemaVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Пакет переиспользует описания общих реквизитов, но не их применимость к конкретному объекту. */
class CommonAttributeUsageBatchTest {

  private static final SchemaVersion VERSION = SchemaVersion.V2_20;
  private static final String CATALOG = "Catalogs/Справочник1.xml";
  private static final String REGISTER = "AccumulationRegisters/РегистрНакопления1.xml";
  private static final String NAME = "ОбщийРеквизит1";
  private static final String ATTRIBUTE = "CommonAttributes/" + NAME + ".xml";

  @TempDir Path tempDir;

  @Test
  void одинОбходНаКонфигурациюСвояПрименимостьУКаждогоОбъекта() throws Exception {
    Path first = project("первая");
    Path second = project("вторая");
    writeUsage(first, "Use", "DontUse");
    writeUsage(second, "DontUse", "Use");
    Files.writeString(first.resolve("CommonAttributes/Битый.xml"), "<MetaDataObject>");

    List<Path> visits = new ArrayList<>();
    MdQueryTables.BatchReader reader = countingReader(visits);
    Map<String, Object> catalog = reader.read(first.resolve(CATALOG), VERSION, "ru");
    Map<String, Object> otherCatalog = reader.read(second.resolve(CATALOG), VERSION, "ru");
    Map<String, Object> register = reader.read(first.resolve(REGISTER), VERSION, "ru");
    Map<String, Object> otherRegister = reader.read(second.resolve(REGISTER), VERSION, "ru");

    assertThat(mainFields(catalog)).contains(NAME);
    assertThat(mainFields(register)).doesNotContain(NAME);
    assertThat(mainFields(otherCatalog)).doesNotContain(NAME);
    assertThat(mainFields(otherRegister)).contains(NAME);
    assertThat(String.valueOf(catalog.get("notes"))).contains("Общий реквизит Битый не прочитан");
    assertThat(String.valueOf(register.get("notes"))).contains("Общий реквизит Битый не прочитан");
    assertThat(String.valueOf(otherCatalog.get("notes"))).doesNotContain("Битый");
    assertThat(visits).containsExactly(first.resolve("CommonAttributes"), second.resolve("CommonAttributes"));
  }

  @Test
  void новыйПакетВидитРеквизитПослеПустогоКаталога() throws Exception {
    Path project = project("выгрузка");
    List<Path> visits = new ArrayList<>();
    MdQueryTables.BatchReader first = countingReader(visits);
    assertThat(mainFields(first.read(project.resolve(CATALOG), VERSION, "ru"))).doesNotContain(NAME);
    assertThat(mainFields(first.read(project.resolve(REGISTER), VERSION, "ru"))).doesNotContain(NAME);
    assertThat(visits).containsExactly(project.resolve("CommonAttributes"));

    writeUsage(project, "Use", "Use");
    MdQueryTables.BatchReader second = countingReader(visits);
    for (String file : List.of(CATALOG, REGISTER)) {
      Path object = project.resolve(file);
      Map<String, Object> answer = second.read(object, VERSION, "ru");
      assertThat(mainFields(answer)).contains(NAME);
      assertThat(answer).isEqualTo(MdQueryTables.read(object, VERSION, "ru"));
    }
    assertThat(visits).containsExactly(project.resolve("CommonAttributes"), project.resolve("CommonAttributes"));
  }

  private static MdQueryTables.BatchReader countingReader(List<Path> visits) {
    return new MdQueryTables.BatchReader(new CommonAttributeUsage((directory, edt) -> {
      visits.add(directory);
      return CommonAttributeUsage.files(directory, edt);
    }));
  }

  private Path project(String name) throws IOException {
    Path root = tempDir.resolve(name);
    Path bare = SamplesSubmodulePaths.bareObjects(VERSION);
    for (String file : List.of("Configuration.xml", CATALOG, REGISTER)) {
      Files.createDirectories(root.resolve(file).getParent());
      Files.copy(bare.resolve(file), root.resolve(file));
    }
    Files.createDirectories(root.resolve("CommonAttributes"));
    return root;
  }

  private static void writeUsage(Path root, String catalogUse, String registerUse) throws IOException {
    String xml = Files.readString(SamplesSubmodulePaths.bareObjects(VERSION).resolve(ATTRIBUTE));
    assertThat(xml).containsOnlyOnce("<Content/>");
    String item = "<xr:Item><xr:Metadata>%s</xr:Metadata><xr:Use>%s</xr:Use><xr:ConditionalSeparation/></xr:Item>";
    Files.writeString(root.resolve(ATTRIBUTE), xml.replace("<Content/>", "<Content>"
      + item.formatted("Catalog.Справочник1", catalogUse)
      + item.formatted("AccumulationRegister.РегистрНакопления1", registerUse) + "</Content>"));
  }

  @SuppressWarnings("unchecked")
  private static List<String> mainFields(Map<String, Object> answer) {
    var tables = (List<Map<String, Object>>) answer.get("tables");
    var fields = (List<Map<String, Object>>) tables.get(0).get("fields");
    return fields.stream().map(field -> (String) field.get("name")).toList();
  }
}
