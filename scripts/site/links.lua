-- Rewrites the links of one repository Markdown file for the site (scripts/site/build_site.py):
-- links to documents that are site pages go to those pages, images under docs/ go to their copies,
-- and links to any other repository file or folder go to it on GitHub. Fails on a link to a path
-- that does not exist, so the site never links into nothing.
--
-- A link whose text is just a Markdown document's path, such as docs/TUTORIAL.md, shows the page's
-- title.
--
-- Metadata: source (the file's repository path), pages (path=page|title;...), repo (GitHub URL),
-- branch.

local source, pages, titles, repo, branch = nil, {}, {}, nil, nil

local function resolve(base_dir, path)
  local parts = {}
  local joined = base_dir == "" and path or (base_dir .. "/" .. path)
  for part in joined:gmatch("[^/]+") do
    if part == ".." then
      if #parts == 0 then error("link leaves the repository: " .. path .. " in " .. source) end
      table.remove(parts)
    elseif part ~= "." then
      table.insert(parts, part)
    end
  end
  return table.concat(parts, "/")
end

local function is_directory(path)
  return pcall(pandoc.system.list_directory, path)
end

local function exists(path)
  if is_directory(path) then return true end
  local file = io.open(path, "r")
  if file then file:close() return true end
  return false
end

local function rewrite(target)
  if target:match("^%a[%w+.-]*:") or target:sub(1, 1) == "#" or target == "" then
    return target
  end
  local path, fragment = target:match("^([^#]*)(#?.*)$")
  local base_dir = source:match("^(.*)/[^/]*$") or ""
  local full = resolve(base_dir, path)
  if pages[full] then
    return pages[full] .. fragment
  end
  if not exists(full) then
    error("broken link to " .. target .. " in " .. source)
  end
  if full:match("^docs/tutorial/") or full:match("^docs/examples/") then
    return full:sub(6) .. fragment
  end
  local kind = is_directory(full) and "tree" or "blob"
  return repo .. "/" .. kind .. "/" .. branch .. "/" .. full .. fragment
end

return {
  {
    Meta = function(meta)
      source = pandoc.utils.stringify(meta.source)
      repo = pandoc.utils.stringify(meta.repo)
      branch = pandoc.utils.stringify(meta.branch)
      for entry in pandoc.utils.stringify(meta.pages):gmatch("[^;]+") do
        local from, to, title = entry:match("^(.-)=(.-)|(.*)$")
        pages[from] = to
        titles[from] = title
      end
    end,
  },
  {
    Link = function(link)
      local original = link.target
      link.target = rewrite(original)
      local path = original:match("^([^#]*)")
      local base_dir = source:match("^(.*)/[^/]*$") or ""
      if path ~= "" and not original:match("^%a[%w+.-]*:") then
        local full = resolve(base_dir, path)
        if titles[full] and titles[full] ~= "" and pandoc.utils.stringify(link.content) == path then
          link.content = pandoc.Inlines(titles[full])
        end
      end
      return link
    end,
    Image = function(image)
      image.src = rewrite(image.src)
      return image
    end,
  },
}
